package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityIntegrationTest extends SharedIntegrationTest {

  private static final String ADMIN_SUBJECT = "subject-security-admin";
  private static final String STAFF_SUBJECT = "subject-security-staff";
  private static final String ALICE_SUBJECT = "subject-security-alice";
  private static final String BOB_SUBJECT = "subject-security-bob";
  private static final String AUTH_EVENTS_SECRET = SharedTestInfrastructure.AUTH_EVENTS_SECRET;
  private static final String ADMIN_EMAIL = "admin.security@example.test";
  private static final String STAFF_EMAIL = "staff.security@example.test";
  private static final String ALICE_EMAIL = "alice.security@example.test";
  private static final String BOB_EMAIL = "bob.security@example.test";
  private static final String LONE_EMAIL = "lone.security@example.test";
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PersonRepository personRepository;
  @Autowired private UserAccountRepository userAccountRepository;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  private UUID adminPersonId;
  private UUID staffPersonId;
  private UUID alicePersonId;
  private UUID bobPersonId;

  @BeforeEach
  void setUp() {
    SharedTestInfrastructure.resetState();
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    jdbcTemplate.update("delete from session_revocations");
    jdbcTemplate.update("delete from user_account_profiles");
    jdbcTemplate.update("delete from user_accounts");
    jdbcTemplate.update("delete from persons");

    adminPersonId =
        saveAccount(ADMIN_EMAIL, "Admin", "Ada", ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR));
    staffPersonId =
        saveAccount(
            STAFF_EMAIL, "Staff", "Sofia", STAFF_SUBJECT, Set.of(Profile.PERSONNEL_ADMINISTRATIF));
    alicePersonId = saveAccount(ALICE_EMAIL, "Martin", "Alice", ALICE_SUBJECT, Set.of());
    bobPersonId = saveAccount(BOB_EMAIL, "Bernard", "Bob", BOB_SUBJECT, Set.of());
    personRepository.save(
        Person.create("Isole", "Ines", LocalDate.of(1992, 3, 4), LONE_EMAIL, null));
  }

  @Test
  void exposesSecurityHeadersOnApiResponses() {
    EntityExchangeResult<String> response = get("/api/v1/me", IDENTITY.tokenFor(ADMIN_SUBJECT));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    HttpHeaders headers = response.getResponseHeaders();
    assertThat(headers.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(headers.getFirst("X-Frame-Options")).isEqualTo("DENY");
    assertThat(headers.getFirst(HttpHeaders.CACHE_CONTROL)).contains("no-store", "no-cache");
    assertThat(headers.getFirst(HttpHeaders.PRAGMA)).isEqualTo("no-cache");
    assertThat(headers.getFirst(HttpHeaders.EXPIRES)).isEqualTo("0");
    assertThat(headers.getFirst(HttpHeaders.CONTENT_TYPE))
        .startsWith(MediaType.APPLICATION_JSON_VALUE);
    assertThat(headers.containsHeader("X-Powered-By")).isFalse();

    EntityExchangeResult<String> unauthorized =
        client
            .get()
            .uri("/api/v1/me")
            .exchange()
            .expectStatus()
            .isUnauthorized()
            .expectBody(String.class)
            .returnResult();
    assertThat(unauthorized.getResponseHeaders().getFirst("X-Content-Type-Options"))
        .isEqualTo("nosniff");
    assertThat(unauthorized.getResponseHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE))
        .startsWith("Bearer");
  }

  @Test
  void enforcesCorsAllowedAndForeignOrigins() {
    EntityExchangeResult<String> preflight =
        client
            .options()
            .uri("/api/v1/me")
            .header(HttpHeaders.ORIGIN, "http://localhost:5173")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    assertThat(preflight.getResponseHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
        .isEqualTo("http://localhost:5173");
    assertThat(preflight.getResponseHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS))
        .contains("GET");
    assertThat(
            preflight
                .getResponseHeaders()
                .getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS)
                .toLowerCase())
        .contains("authorization", "content-type");

    EntityExchangeResult<String> allowedGet =
        client
            .get()
            .uri("/api/v1/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(ADMIN_SUBJECT))
            .header(HttpHeaders.ORIGIN, "http://localhost:5173")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    assertThat(allowedGet.getResponseHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
        .isEqualTo("http://localhost:5173");
    assertThat(allowedGet.getResponseHeaders().getFirst(HttpHeaders.VARY)).contains("Origin");

    EntityExchangeResult<String> foreignPreflight =
        client
            .options()
            .uri("/api/v1/me")
            .header(HttpHeaders.ORIGIN, "http://evil.example")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(
            foreignPreflight.getResponseHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
        .isNull();

    EntityExchangeResult<String> foreignGet =
        client
            .get()
            .uri("/api/v1/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(ADMIN_SUBJECT))
            .header(HttpHeaders.ORIGIN, "http://evil.example")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(foreignGet.getResponseHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
        .isNull();
  }

  @Test
  void followsStatelessBearerCsrfContractWithoutSessionCookie() {
    EntityExchangeResult<String> me = get("/api/v1/me", IDENTITY.tokenFor(ADMIN_SUBJECT));
    assertThat(me.getResponseHeaders().get(HttpHeaders.SET_COOKIE)).isNull();

    EntityExchangeResult<String> anonymousMutation =
        client
            .post()
            .uri("/api/v1/persons")
            .header(HttpHeaders.COOKIE, "JSESSIONID=contrefait")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{}")
            .exchange()
            .expectStatus()
            .isUnauthorized()
            .expectBody(String.class)
            .returnResult();
    assertThat(anonymousMutation.getResponseHeaders().get(HttpHeaders.SET_COOKIE)).isNull();
    assertThat(anonymousMutation.getResponseHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE))
        .startsWith("Bearer");

    EntityExchangeResult<String> bearerMutationWithoutCsrfToken =
        post("/api/v1/persons", IDENTITY.tokenFor(ADMIN_SUBJECT), "{}");
    assertThat(bearerMutationWithoutCsrfToken.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(bearerMutationWithoutCsrfToken).path("code").asString())
        .isEqualTo("VALIDATION_ERROR");
    assertThat(bearerMutationWithoutCsrfToken.getResponseHeaders().get(HttpHeaders.SET_COOKIE))
        .isNull();
  }

  @Test
  void validatesInputsWithStableCodesAndWithoutLeakingInternals() {
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    int personsBefore = count("persons");
    int accountsBefore = count("user_accounts");
    int profilesBefore = count("user_account_profiles");

    assertError(get("/api/v1/persons/pas-un-uuid", adminToken), 400, "INVALID_REQUEST");
    assertError(get("/api/v1/persons/pas-un-uuid/account", adminToken), 400, "INVALID_REQUEST");
    assertError(get("/api/v1/audit-log?personId=pas-un-uuid", adminToken), 400, "INVALID_REQUEST");
    assertError(get("/api/v1/audit-log?from=pas-une-date", adminToken), 400, "INVALID_REQUEST");
    assertError(get("/api/v1/audit-log?eventType=INCONNU", adminToken), 400, "INVALID_REQUEST");
    assertError(
        get("/api/v1/permission-matrix/profiles/INCONNU/effective-permissions", adminToken),
        404,
        "PROFILE_NOT_FOUND");
    assertError(post("/api/v1/persons", adminToken, "{"), 400, "INVALID_REQUEST");

    EntityExchangeResult<String> invalidPeriod =
        get("/api/v1/audit-log?from=2026-12-23T10:00:00Z&to=2026-12-22T10:00:00Z", adminToken);
    assertError(invalidPeriod, 400, "VALIDATION_ERROR");
    assertThat(fieldErrors(body(invalidPeriod))).containsExactly(tuple("period", "INVALID_PERIOD"));

    EntityExchangeResult<String> invalidPagination =
        get("/api/v1/persons?page=-1&size=101", adminToken);
    assertError(invalidPagination, 400, "VALIDATION_ERROR");
    assertThat(fieldErrors(body(invalidPagination)))
        .containsExactlyInAnyOrder(tuple("page", "OUT_OF_RANGE"), tuple("size", "OUT_OF_RANGE"));

    EntityExchangeResult<String> invalidPerson =
        post(
            "/api/v1/persons",
            adminToken,
            """
            {"lastName":"","firstName":"Ada","birthDate":"2999-01-01","email":"pas-un-email"}
            """);
    assertError(invalidPerson, 400, "VALIDATION_ERROR");
    assertThat(fieldErrors(body(invalidPerson)))
        .containsExactlyInAnyOrder(
            tuple("lastName", "REQUIRED"),
            tuple("birthDate", "INVALID_BIRTH_DATE"),
            tuple("email", "INVALID_EMAIL"));

    EntityExchangeResult<String> invalidLengths =
        post(
            "/api/v1/persons",
            adminToken,
            """
            {"lastName":"%s","firstName":"Ada","birthDate":"1990-01-01",
             "email":"%s","phone":"%s"}
            """
                .formatted("a".repeat(201), "a".repeat(310) + "@example.test", "1".repeat(41)));
    assertError(invalidLengths, 400, "VALIDATION_ERROR");
    assertThat(fieldErrors(body(invalidLengths)))
        .containsExactlyInAnyOrder(
            tuple("lastName", "TOO_LONG"), tuple("email", "TOO_LONG"), tuple("phone", "TOO_LONG"));

    assertError(
        post(
            "/api/v1/persons",
            adminToken,
            """
            {"lastName":"Dupont","firstName":"Ada","birthDate":"15/06/1990",
             "email":"ada.dupont@example.test"}
            """),
        400,
        "INVALID_REQUEST");

    EntityExchangeResult<String> emptyProfiles =
        post("/api/v1/persons/" + alicePersonId + "/account", adminToken, "{\"profiles\":[]}");
    assertError(emptyProfiles, 400, "VALIDATION_ERROR");
    assertThat(fieldErrors(body(emptyProfiles))).containsExactly(tuple("profiles", "REQUIRED"));

    assertThat(count("persons")).isEqualTo(personsBefore);
    assertThat(count("user_accounts")).isEqualTo(accountsBefore);
    assertThat(count("user_account_profiles")).isEqualTo(profilesBefore);
  }

  private int count(String table) {
    Integer value = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
    return value == null ? 0 : value;
  }

  @Test
  void enforcesIdorProtectionsBoundsMeToTokenSubjectAndHidesUnknownIdentifiers() throws Exception {
    String staffToken = IDENTITY.tokenFor(STAFF_SUBJECT);
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String aliceToken = IDENTITY.tokenFor(ALICE_SUBJECT);
    UUID unknownId = UUID.randomUUID();

    List<EntityExchangeResult<String>> forbidden =
        List.of(
            get("/api/v1/persons", staffToken),
            get("/api/v1/persons/" + adminPersonId, staffToken),
            get("/api/v1/persons/" + unknownId, staffToken),
            post(
                "/api/v1/persons",
                staffToken,
                """
                {"lastName":"Autre","firstName":"Personne","birthDate":"1990-01-01",
                 "email":"autre.security@example.test"}
                """),
            post("/api/v1/persons/" + adminPersonId + "/anonymize", staffToken, null),
            get("/api/v1/audit-log", staffToken),
            get("/api/v1/persons/" + adminPersonId + "/account", staffToken),
            post(
                "/api/v1/persons/" + adminPersonId + "/account",
                staffToken,
                "{\"profiles\":[\"INTERVENANT\"]}"),
            post(
                "/api/v1/persons/" + adminPersonId + "/account/profiles",
                staffToken,
                "{\"profile\":\"ADMINISTRATEUR\"}"),
            request(
                HttpMethod.DELETE,
                "/api/v1/persons/" + adminPersonId + "/account/profiles/ADMINISTRATEUR",
                staffToken,
                null),
            post("/api/v1/persons/" + adminPersonId + "/account/sessions/revoke", staffToken, null),
            get("/api/v1/permission-matrix", staffToken),
            get("/api/v1/permission-matrix/history", staffToken),
            post(
                "/api/v1/permission-matrix/profiles/ADMINISTRATEUR/permissions",
                staffToken,
                "{\"module\":\"person\",\"feature\":\"person\",\"action\":\"DELETE\"}"));
    for (EntityExchangeResult<String> response : forbidden) {
      assertError(response, 403, "ACCESS_DENIED");
      assertThat(body(response).toString())
          .doesNotContain(ADMIN_EMAIL, STAFF_EMAIL, ALICE_EMAIL, "Ada");
    }

    EntityExchangeResult<String> spoofedMe =
        client
            .get()
            .uri("/api/v1/me?personId=" + bobPersonId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
            .header("X-Person-Id", bobPersonId.toString())
            .header("X-User-Id", BOB_SUBJECT)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    JsonNode meetBody = body(spoofedMe);
    assertThat(meetBody.path("personId").asString()).isEqualTo(alicePersonId.toString());
    assertThat(meetBody.path("email").asString()).isEqualTo(ALICE_EMAIL);
    assertThat(meetBody.path("lastName").asString()).isEqualTo("Martin");
    assertThat(meetBody.toString()).doesNotContain(bobPersonId.toString(), BOB_EMAIL, "Bernard");

    postAuthEvent("evt-alice", "LOGIN_SUCCEEDED", ALICE_SUBJECT);
    postAuthEvent("evt-bob", "LOGIN_SUCCEEDED", BOB_SUBJECT);
    EntityExchangeResult<String> spoofedHistory =
        client
            .get()
            .uri("/api/v1/me/login-history?personId=" + bobPersonId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
            .header("X-Person-Id", bobPersonId.toString())
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    JsonNode history = body(spoofedHistory);
    assertThat(history.path("totalElements").asLong()).isEqualTo(1);
    assertThat(history.path("items").toString()).contains("evt-alice").doesNotContain("evt-bob");

    String unknownSubjectToken = IDENTITY.tokenFor("subject-inconnu");
    assertError(get("/api/v1/me", unknownSubjectToken), 404, "ACCOUNT_NOT_FOUND");
    assertError(get("/api/v1/persons", unknownSubjectToken), 403, "ACCESS_DENIED");

    EntityExchangeResult<String> unknownPerson = get("/api/v1/persons/" + unknownId, adminToken);
    assertError(unknownPerson, 404, "PERSON_NOT_FOUND");
    assertThat(unknownPerson.getResponseBody()).doesNotContain(LONE_EMAIL, "Isole", "Ines");

    EntityExchangeResult<String> missingAccount =
        get("/api/v1/persons/" + alicePersonId + "/account", adminToken);
    assertThat(missingAccount.getStatus()).isEqualTo(HttpStatus.OK);

    UUID lonePersonId = personRepository.findByEmail(LONE_EMAIL).map(Person::id).orElseThrow();
    EntityExchangeResult<String> loneAccount =
        get("/api/v1/persons/" + lonePersonId + "/account", adminToken);
    assertError(loneAccount, 404, "ACCOUNT_NOT_FOUND");
    assertThat(loneAccount.getResponseBody()).doesNotContain(LONE_EMAIL, "Isole", "Ines");
  }

  private UUID saveAccount(
      String email, String lastName, String firstName, String subject, Set<String> profiles) {
    Person person =
        personRepository.save(
            Person.create(lastName, firstName, LocalDate.of(1990, 1, 1), email, null));
    userAccountRepository.save(
        UserAccount.create(person.id(), subject, profiles).acceptInvitation());
    return person.id();
  }

  private EntityExchangeResult<String> get(String uri, String token) {
    return request(HttpMethod.GET, uri, token, null);
  }

  private EntityExchangeResult<String> post(String uri, String token, String body) {
    return request(HttpMethod.POST, uri, token, body);
  }

  private EntityExchangeResult<String> request(
      HttpMethod method, String uri, String token, String body) {
    RestTestClient.RequestBodySpec spec =
        client
            .method(method)
            .uri(uri)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .accept(MediaType.APPLICATION_JSON);
    if (body != null) {
      return spec.contentType(MediaType.APPLICATION_JSON)
          .body(body)
          .exchange()
          .expectBody(String.class)
          .returnResult();
    }
    return spec.exchange().expectBody(String.class).returnResult();
  }

  private void assertError(EntityExchangeResult<String> response, int status, String code) {
    assertThat(response.getStatus()).isEqualTo(HttpStatus.valueOf(status));
    JsonNode error = body(response);
    assertThat(error.path("code").asString()).isEqualTo(code);
    assertThat(error.path("message").asString()).isNotBlank();
    assertThat(response.getResponseBody()).doesNotContain("Exception", "at fr.unify", "java.");
  }

  private void postAuthEvent(String eventId, String eventType, String subject) {
    Map<String, Object> payload =
        Map.of(
            "eventId", eventId,
            "eventType", eventType,
            "subject", subject,
            "occurredAt", "2026-12-22T10:15:30Z",
            "details", Map.of());
    client
        .post()
        .uri("/api/v1/internal/auth-events")
        .header("X-Unify-Service-Secret", AUTH_EVENTS_SECRET)
        .contentType(MediaType.APPLICATION_JSON)
        .body(json.writeValueAsString(payload))
        .exchange()
        .expectStatus()
        .isAccepted();
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }

  private static List<org.assertj.core.groups.Tuple> fieldErrors(JsonNode error) {
    List<org.assertj.core.groups.Tuple> errors = new ArrayList<>();
    for (JsonNode detail : error.path("details")) {
      errors.add(tuple(detail.path("field").asString(), detail.path("code").asString()));
    }
    return errors;
  }
}
