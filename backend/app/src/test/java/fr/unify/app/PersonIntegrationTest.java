package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import fr.unify.identity.application.AuditChainVerification;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.person.application.DuplicatePersonEmailException;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PersonIntegrationTest {

  private static final TestIdentityServer IDENTITY = new TestIdentityServer();
  private static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", IDENTITY::issuer);
    registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", IDENTITY::jwkSetUri);
  }

  @AfterAll
  static void closeServers() {
    OTLP.close();
    IDENTITY.close();
  }

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private PersonRepository personRepository;

  @Autowired private VerifyAuditChainUseCase verifyAuditChainUseCase;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  private static final UUID ADMIN_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000101");
  private static final UUID ADMIN_ACCOUNT_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000102");

  @BeforeEach
  void setUp() {
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    jdbcTemplate.update("delete from user_account_profiles");
    jdbcTemplate.update("delete from user_accounts");
    jdbcTemplate.update("delete from persons");
    seedAdministratorAccount();
  }

  private void seedAdministratorAccount() {
    jdbcTemplate.update(
        "insert into persons (id, last_name, first_name, birth_date, email) values (?, ?, ?, ?, ?)",
        ADMIN_PERSON_ID,
        "Système",
        "Administrateur",
        LocalDate.of(1980, 1, 1),
        "administrateur@example.test");
    jdbcTemplate.update(
        "insert into user_accounts (id, person_id, subject, status, invitation_status)"
            + " values (?, ?, ?, ?, ?)",
        ADMIN_ACCOUNT_ID,
        ADMIN_PERSON_ID,
        "unify-user",
        "ACTIVE",
        "ACCEPTED");
    jdbcTemplate.update(
        "insert into user_account_profiles (user_account_id, profile) values (?, ?)",
        ADMIN_ACCOUNT_ID,
        "ADMINISTRATEUR");
    jdbcTemplate.update(
        "insert into user_account_profiles (user_account_id, profile) values (?, ?)",
        ADMIN_ACCOUNT_ID,
        "ELEVE_ADHERENT");
  }

  @Test
  void migratesPersonSchemaWithExpectedColumnsAndConstraints() {
    Integer appliedMigrations =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '2' and success = true",
            Integer.class);
    List<String> columns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'persons'
            order by ordinal_position
            """,
            String.class);
    Integer emailUniqueConstraint =
        jdbcTemplate.queryForObject(
            "select count(*) from pg_constraint where conname = 'uq_persons_email' and contype = 'u'",
            Integer.class);

    assertThat(appliedMigrations).isEqualTo(1);
    assertThat(columns)
        .containsExactly(
            "id", "last_name", "first_name", "birth_date", "email", "phone", "created_at");
    assertThat(emailUniqueConstraint).isEqualTo(1);
  }

  @Test
  void persistsAndReadsPersonThroughRepository() {
    Person saved =
        personRepository.save(
            Person.create(
                "Dupont",
                "Marie",
                LocalDate.of(1990, 5, 12),
                "marie.dupont@example.test",
                "0612345678"));

    Person found = personRepository.findById(saved.id()).orElseThrow();
    assertThat(found.id()).isEqualTo(saved.id());
    assertThat(found.lastName()).isEqualTo("Dupont");
    assertThat(found.firstName()).isEqualTo("Marie");
    assertThat(found.birthDate()).isEqualTo(LocalDate.of(1990, 5, 12));
    assertThat(found.email()).isEqualTo("marie.dupont@example.test");
    assertThat(found.phone()).isEqualTo("0612345678");
    assertThat(personRepository.existsByEmail("marie.dupont@example.test")).isTrue();
    assertThat(personRepository.existsByEmail("inconnu@example.test")).isFalse();

    assertThatThrownBy(() ->
            personRepository.save(
                Person.create(
                    "Autre",
                    "Personne",
                    LocalDate.of(1985, 3, 2),
                    "marie.dupont@example.test",
                    null)))
        .isInstanceOf(DuplicatePersonEmailException.class);
  }

  @Test
  void rejectsPersonsEndpointsWithoutValidToken() {
    client.get().uri("/api/v1/persons").exchange().expectStatus().isUnauthorized();
    client
        .post()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer invalide")
        .contentType(MediaType.APPLICATION_JSON)
        .body("{}")
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void createsPersonAndReturnsDetail() {
    EntityExchangeResult<String> created =
        postPerson(
            """
            {
              "lastName": " Dupont ",
              "firstName": "Marie",
              "birthDate": "1990-05-12",
              "email": " Marie.Dupont@Example.TEST ",
              "phone": " +33 6 12 34 56 78 "
            }
            """);

    assertThat(created.getStatus()).isEqualTo(HttpStatus.CREATED);
    JsonNode createdBody = body(created);
    UUID id = UUID.fromString(createdBody.path("id").asString());
    assertThat(created.getResponseHeaders().getFirst(HttpHeaders.LOCATION))
        .isEqualTo("/api/v1/persons/" + id);
    assertThat(createdBody.path("lastName").asString()).isEqualTo("Dupont");
    assertThat(createdBody.path("firstName").asString()).isEqualTo("Marie");
    assertThat(createdBody.path("birthDate").asString()).isEqualTo("1990-05-12");
    assertThat(createdBody.path("email").asString()).isEqualTo("marie.dupont@example.test");
    assertThat(createdBody.path("phone").asString()).isEqualTo("+33 6 12 34 56 78");
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from persons where email = ?",
                Integer.class,
                "marie.dupont@example.test"))
        .isEqualTo(1);

    EntityExchangeResult<String> detail =
        client
            .get()
            .uri("/api/v1/persons/{id}", id)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.validToken())
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode detailBody = body(detail);
    assertThat(detailBody.path("id").asString()).isEqualTo(id.toString());
    assertThat(detailBody.path("email").asString()).isEqualTo("marie.dupont@example.test");
  }

  @Test
  void rejectsDuplicateEmailWithConflictCode() {
    assertThat(
            postPerson(
                    """
                    {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12",
                     "email":"marie.dupont@example.test"}
                    """)
                .getStatus())
        .isEqualTo(HttpStatus.CREATED);

    EntityExchangeResult<String> duplicate =
        postPerson(
            """
            {"lastName":"Autre","firstName":"Personne","birthDate":"1985-03-02",
             "email":"  MARIE.DUPONT@Example.test "}
            """);

    assertThat(duplicate.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(duplicate).path("code").asString()).isEqualTo("PERSON_EMAIL_ALREADY_EXISTS");
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from persons where email = ?",
                Integer.class,
                "marie.dupont@example.test"))
        .isEqualTo(1);
  }

  @Test
  void returnsStableValidationCodesForInvalidPerson() {
    EntityExchangeResult<String> response =
        postPerson(
            """
            {"lastName":"","firstName":"Marie","birthDate":"2999-01-01",
             "email":"pas-un-email"}
            """);

    assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    JsonNode error = body(response);
    assertThat(error.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(error))
        .containsExactly(
            tuple("lastName", "REQUIRED"),
            tuple("birthDate", "INVALID_BIRTH_DATE"),
            tuple("email", "INVALID_EMAIL"));
  }

  @Test
  void returnsStableValidationCodesForInvalidPagination() {
    EntityExchangeResult<String> response = get("/api/v1/persons?page=-1&size=0");

    assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    JsonNode error = body(response);
    assertThat(error.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(error))
        .containsExactly(tuple("page", "OUT_OF_RANGE"), tuple("size", "OUT_OF_RANGE"));
  }

  @Test
  void returnsInvalidRequestForMalformedInput() {
    EntityExchangeResult<String> malformedBody = postPerson("{");
    assertThat(malformedBody.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformedBody).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> invalidUuid = get("/api/v1/persons/pas-un-uuid");
    assertThat(invalidUuid.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(invalidUuid).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> invalidPageType = get("/api/v1/persons?page=abc");
    assertThat(invalidPageType.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(invalidPageType).path("code").asString()).isEqualTo("INVALID_REQUEST");
  }

  @Test
  void returnsNotFoundForUnknownPerson() {
    EntityExchangeResult<String> response = get("/api/v1/persons/" + UUID.randomUUID());

    assertThat(response.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_NOT_FOUND");
  }

  @Test
  void listsPersonsWithPagination() {
    createPerson("Martin", "Alice", "alice.martin@example.test");
    createPerson("Bernard", "Bruno", "bruno.bernard@example.test");
    createPerson("Dupont", "Chloé", "chloe.dupont@example.test");

    JsonNode firstPage = body(get("/api/v1/persons?page=0&size=2"));
    assertThat(personNames(firstPage)).containsExactly("Bernard Bruno", "Dupont Chloé");
    assertThat(firstPage.path("page").asInt()).isEqualTo(0);
    assertThat(firstPage.path("size").asInt()).isEqualTo(2);
    assertThat(firstPage.path("totalElements").asLong()).isEqualTo(4);
    assertThat(firstPage.path("totalPages").asInt()).isEqualTo(2);

    JsonNode secondPage = body(get("/api/v1/persons?page=1&size=2"));
    assertThat(personNames(secondPage)).containsExactly("Martin Alice", "Système Administrateur");
    assertThat(secondPage.path("page").asInt()).isEqualTo(1);
  }

  @Test
  void exposesPersonOperationsInRuntimeOpenApiDocument() {
    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/v3/api-docs")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode document = body(response);
    JsonNode persons = document.path("paths").path("/api/v1/persons");
    assertThat(persons.path("post").path("operationId").asString()).isEqualTo("createPerson");
    assertThat(persons.path("get").path("operationId").asString()).isEqualTo("listPersons");
    assertThat(
            document
                .path("paths")
                .path("/api/v1/persons/{id}")
                .path("get")
                .path("operationId")
                .asString())
        .isEqualTo("getPerson");
    assertThat(
            document
                .path("paths")
                .path("/api/v1/persons/{id}/anonymize")
                .path("post")
                .path("operationId")
                .asString())
        .isEqualTo("anonymizePerson");
    assertThat(document.path("components").path("schemas").has("PersonResponse")).isTrue();
    assertThat(document.path("components").path("schemas").has("PersonPageResponse")).isTrue();
    assertThat(document.path("components").path("schemas").has("ApiError")).isTrue();
  }

  @Test
  void searchesPersonsByLastNameFirstNameOrEmail() {
    createPerson("Dupont", "Marie", "marie.dupont@example.test");
    createPerson("Bernard", "Paul", "paul.bernard@example.test");
    createPerson("Martin", "Sophie", "sophie.martin@example.test");

    assertThat(personNames(body(get("/api/v1/persons?search=DUPONT"))))
        .containsExactly("Dupont Marie");
    assertThat(personNames(body(get("/api/v1/persons?search=sophie"))))
        .containsExactly("Martin Sophie");
    assertThat(personNames(body(get("/api/v1/persons?search=paul.bernard@"))))
        .containsExactly("Bernard Paul");
    assertThat(personNames(body(get("/api/v1/persons?search=mar"))))
        .containsExactly("Dupont Marie", "Martin Sophie");

    JsonNode noMatch = body(get("/api/v1/persons?search=zzz"));
    assertThat(noMatch.path("items").isEmpty()).isTrue();
    assertThat(noMatch.path("totalElements").asLong()).isZero();
  }

  @Test
  void deniesPersonEndpointsToNonAdministratorProfilesWithExplicitForbidden() {
    UUID personId = createPersonRow("Martin", "Paul", "paul.martin@example.test");
    UUID accountId = UUID.randomUUID();
    jdbcTemplate.update(
        "insert into user_accounts (id, person_id, subject, status, invitation_status)"
            + " values (?, ?, ?, ?, ?)",
        accountId,
        personId,
        "unify-intervenant",
        "ACTIVE",
        "ACCEPTED");
    jdbcTemplate.update(
        "insert into user_account_profiles (user_account_id, profile) values (?, ?)",
        accountId,
        "INTERVENANT");
    jdbcTemplate.update(
        "insert into user_account_profiles (user_account_id, profile) values (?, ?)",
        accountId,
        "ELEVE_ADHERENT");
    String token = IDENTITY.tokenFor("unify-intervenant");

    EntityExchangeResult<String> list = get("/api/v1/persons", token);
    assertThat(list.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(list).path("code").asString()).isEqualTo("ACCESS_DENIED");

    EntityExchangeResult<String> detail = get("/api/v1/persons/" + personId, token);
    assertThat(detail.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(detail).path("code").asString()).isEqualTo("ACCESS_DENIED");

    EntityExchangeResult<String> create =
        postPerson(
            """
            {"lastName":"Autre","firstName":"Personne","birthDate":"1990-05-12",
             "email":"autre.personne@example.test"}
            """,
            token);
    assertThat(create.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(create).path("code").asString()).isEqualTo("ACCESS_DENIED");
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from persons where email = ?",
                Integer.class,
                "autre.personne@example.test"))
        .isZero();
  }

  @Test
  void deniesPersonEndpointsWhenAuthenticatedSubjectHasNoAccount() {
    EntityExchangeResult<String> response =
        get("/api/v1/persons", IDENTITY.tokenFor("subject-inconnu"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(response).path("code").asString()).isEqualTo("ACCESS_DENIED");
  }

  @Test
  void deniesPersonEndpointsWhenAdministratorAccountIsDisabled() {
    jdbcTemplate.update(
        "update user_accounts set status = 'DISABLED' where id = ?", ADMIN_ACCOUNT_ID);

    EntityExchangeResult<String> response = get("/api/v1/persons");

    assertThat(response.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(response).path("code").asString()).isEqualTo("ACCESS_DENIED");
  }

  @Test
  void anonymizesPersonIrreversiblyWithAuditReadableByPseudonym() {
    Person target =
        personRepository.save(
            Person.create(
                "Dupont",
                "Marie",
                LocalDate.of(1990, 5, 12),
                "marie.dupont@example.test",
                "0612345678"));
    UUID otherPersonId = createPersonRow("Martin", "Paul", "paul.martin@example.test");
    UUID otherAccountId = UUID.randomUUID();
    jdbcTemplate.update(
        "insert into user_accounts (id, person_id, subject, status, invitation_status)"
            + " values (?, ?, ?, ?, ?)",
        otherAccountId,
        otherPersonId,
        "unify-intervenant",
        "ACTIVE",
        "ACCEPTED");
    jdbcTemplate.update(
        "insert into user_account_profiles (user_account_id, profile) values (?, ?)",
        otherAccountId,
        "INTERVENANT");
    jdbcTemplate.update(
        "insert into user_account_profiles (user_account_id, profile) values (?, ?)",
        otherAccountId,
        "ELEVE_ADHERENT");

    EntityExchangeResult<String> forbidden =
        postAnonymize(target.id(), IDENTITY.tokenFor("unify-intervenant"));
    assertThat(forbidden.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(forbidden).path("code").asString()).isEqualTo("ACCESS_DENIED");
    assertThat(originalDataStillPresent(target.id())).isTrue();

    List<Map<String, Object>> auditBefore = auditSnapshot();
    EntityExchangeResult<String> response = postAnonymize(target.id(), IDENTITY.validToken());
    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    JsonNode anonymized = body(response);
    assertThat(anonymized.path("id").asString()).isEqualTo(target.id().toString());
    assertThat(anonymized.path("lastName").asString()).isNotBlank().isNotEqualTo("Dupont");
    assertThat(anonymized.path("firstName").asString()).isNotBlank().isNotEqualTo("Marie");
    assertThat(anonymized.path("birthDate").asString()).isNotEqualTo("1990-05-12");
    assertThat(anonymized.path("email").asString())
        .isNotEqualTo("marie.dupont@example.test")
        .matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    assertThat(anonymized.path("phone").isNull()).isTrue();

    Map<String, Object> stored =
        jdbcTemplate.queryForMap(
            "select last_name, first_name, birth_date, email, phone from persons where id = ?",
            target.id());
    assertThat(stored.get("last_name")).isNotEqualTo("Dupont");
    assertThat(stored.get("first_name")).isNotEqualTo("Marie");
    assertThat(stored.toString()).doesNotContain("Dupont", "Marie", "1990-05-12", "0612345678");
    assertThat(stored.get("email")).isEqualTo(anonymized.path("email").asString());
    assertThat(stored.get("phone")).isNull();
    assertThat(personRepository.existsByEmail("marie.dupont@example.test")).isFalse();
    assertThat(
            jdbcTemplate.queryForObject(
                "select email from persons where id = ?", String.class, otherPersonId))
        .isEqualTo("paul.martin@example.test");

    List<Map<String, Object>> auditAfter = auditSnapshot();
    assertThat(auditAfter.subList(0, auditBefore.size())).isEqualTo(auditBefore);
    assertThat(auditAfter).hasSize(auditBefore.size() + 1);
    Map<String, Object> anonymizeAudit = auditAfter.getLast();
    assertThat(anonymizeAudit.get("actor")).isEqualTo("unify-user");
    assertThat(anonymizeAudit.get("event_type")).isEqualTo("PERSON_ANONYMIZED");
    String pseudonym = (String) anonymizeAudit.get("person_pseudonym");
    assertThat(pseudonym).isNotBlank().matches("^[0-9a-f]{64}$");

    EntityExchangeResult<String> auditResponse =
        get("/api/v1/audit-log?personId=" + target.id() + "&eventType=PERSON_ANONYMIZED");
    assertThat(auditResponse.getStatus()).isEqualTo(HttpStatus.OK);
    JsonNode auditPage = body(auditResponse);
    assertThat(auditPage.path("totalElements").asLong()).isEqualTo(1);
    JsonNode auditEntry = auditPage.path("items").get(0);
    assertThat(auditEntry.path("eventType").asString()).isEqualTo("PERSON_ANONYMIZED");
    assertThat(auditEntry.path("personPseudonym").asString()).isEqualTo(pseudonym);
    assertThat(auditEntry.path("actor").asString()).isEqualTo("unify-user");

    AuditChainVerification verification = verifyAuditChainUseCase.verify();
    assertThat(verification.valid()).isTrue();
  }

  private EntityExchangeResult<String> postAnonymize(UUID personId, String token) {
    return client
        .post()
        .uri("/api/v1/persons/{id}/anonymize", personId)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectBody(String.class)
        .returnResult();
  }

  private boolean originalDataStillPresent(UUID personId) {
    return Boolean.TRUE.equals(
        jdbcTemplate.queryForObject(
            "select count(*) = 1 from persons"
                + " where id = ? and last_name = 'Dupont' and first_name = 'Marie'"
                + " and email = 'marie.dupont@example.test' and phone = '0612345678'",
            Boolean.class,
            personId));
  }

  private List<Map<String, Object>> auditSnapshot() {
    return jdbcTemplate.queryForList(
        "select sequence, occurred_at, actor, event_type, person_pseudonym, correlation_id,"
            + " details, previous_hash, entry_hash from audit_logs order by sequence");
  }

  private UUID createPersonRow(String lastName, String firstName, String email) {
    Person person =
        personRepository.save(
            Person.create(lastName, firstName, LocalDate.of(1990, 5, 12), email, null));
    return person.id();
  }

  private void createPerson(String lastName, String firstName, String email) {
    EntityExchangeResult<String> response =
        postPerson(
            """
            {"lastName":"%s","firstName":"%s","birthDate":"1990-05-12","email":"%s"}
            """
                .formatted(lastName, firstName, email));
    assertThat(response.getStatus()).isEqualTo(HttpStatus.CREATED);
  }

  private EntityExchangeResult<String> postPerson(String body) {
    return postPerson(body, IDENTITY.validToken());
  }

  private EntityExchangeResult<String> postPerson(String body, String token) {
    return client
        .post()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectBody(String.class)
        .returnResult();
  }

  private EntityExchangeResult<String> get(String uri) {
    return get(uri, IDENTITY.validToken());
  }

  private EntityExchangeResult<String> get(String uri, String token) {
    return client
        .get()
        .uri(uri)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectBody(String.class)
        .returnResult();
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }

  private static List<String> personNames(JsonNode page) {
    List<String> names = new ArrayList<>();
    for (JsonNode item : page.path("items")) {
      names.add(item.path("lastName").asString() + " " + item.path("firstName").asString());
    }
    return names;
  }

  private static List<org.assertj.core.groups.Tuple> fieldErrorCodes(JsonNode error) {
    List<org.assertj.core.groups.Tuple> errors = new ArrayList<>();
    for (JsonNode detail : error.path("details")) {
      errors.add(tuple(detail.path("field").asString(), detail.path("code").asString()));
    }
    return errors;
  }
}
