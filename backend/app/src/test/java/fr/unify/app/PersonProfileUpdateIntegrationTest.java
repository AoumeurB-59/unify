package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PersonProfileUpdateIntegrationTest extends SharedIntegrationTest {

  private static final String PSEUDONYM_KEY = SharedTestInfrastructure.PSEUDONYM_KEY;
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;

  private static final UUID ADMIN_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000701");
  private static final UUID ADMIN_ACCOUNT_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000702");
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PersonRepository personRepository;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private VerifyAuditChainUseCase verifyAuditChainUseCase;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    SharedTestInfrastructure.resetState();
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
        "administrateur.profil@example.test");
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
  void migratesAnonymizationMarkerAndAcceptsPersonUpdatedAuditEvent() {
    Integer applied =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '15' and success = true",
            Integer.class);
    List<String> columns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'persons'
            order by ordinal_position
            """,
            String.class);
    String auditConstraint =
        jdbcTemplate.queryForObject(
            "select pg_get_constraintdef(oid) from pg_constraint"
                + " where conname = 'ck_audit_logs_event_type'",
            String.class);

    assertThat(applied).isEqualTo(1);
    assertThat(columns).contains("anonymized");
    assertThat(auditConstraint).contains("PERSON_UPDATED");
  }

  @Test
  void exposesPhoneOnGetMyProfileWhenProvidedOrAbsent() {
    Person withPhone =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "+33 6 12 34 56 78"));
    createActiveAccount(withPhone.id(), "subject-marie", Profile.INTERVENANT);
    Person withoutPhone =
        personRepository.save(
            Person.create("Martin", "Paul", BIRTH_DATE, "paul.profil@example.test", null));
    createActiveAccount(withoutPhone.id(), "subject-paul", Profile.INTERVENANT);

    EntityExchangeResult<String> marie = getMe(IDENTITY.tokenFor("subject-marie"));
    EntityExchangeResult<String> paul = getMe(IDENTITY.tokenFor("subject-paul"));

    assertThat(marie.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(body(marie).path("phone").asString()).isEqualTo("+33 6 12 34 56 78");
    assertThat(paul.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(body(paul).has("phone")).isTrue();
    assertThat(body(paul).path("phone").isNull()).isTrue();
  }

  @Test
  void updatesOwnProfileIncludingBirthDateAuditsFieldNamesAndPreservesEmailAndOtherPersons() {
    Person marie =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "0612345678"));
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    Person other =
        personRepository.save(
            Person.create("Martin", "Paul", BIRTH_DATE, "paul.autre@example.test", "0700000000"));
    createActiveAccount(other.id(), "subject-paul", Profile.INTERVENANT);
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putMyPerson(
            """
            {
              "id": "%s",
              "personId": "%s",
              "lastName": "  Martin  ",
              "firstName": " Claire ",
              "birthDate": "2000-01-01",
              "email": "pirate@example.test",
              "phone": "  0711223344  "
            }
            """
                .formatted(other.id(), other.id()),
            IDENTITY.tokenFor("subject-marie"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    JsonNode updated = body(response);
    assertThat(updated.path("personId").asString()).isEqualTo(marie.id().toString());
    assertThat(updated.path("lastName").asString()).isEqualTo("Martin");
    assertThat(updated.path("firstName").asString()).isEqualTo("Claire");
    assertThat(updated.path("birthDate").asString()).isEqualTo("2000-01-01");
    assertThat(updated.path("email").asString()).isEqualTo("marie.profil@example.test");
    assertThat(updated.path("phone").asString()).isEqualTo("0711223344");
    assertThat(updated.path("profiles").toString())
        .isEqualTo("[\"INTERVENANT\",\"ELEVE_ADHERENT\"]");

    Map<String, Object> stored =
        jdbcTemplate.queryForMap(
            "select last_name, first_name, birth_date, email, phone, anonymized"
                + " from persons where id = ?",
            marie.id());
    assertThat(stored.get("last_name")).isEqualTo("Martin");
    assertThat(stored.get("first_name")).isEqualTo("Claire");
    assertThat(stored.get("birth_date").toString()).isEqualTo("2000-01-01");
    assertThat(stored.get("email")).isEqualTo("marie.profil@example.test");
    assertThat(stored.get("phone")).isEqualTo("0711223344");
    assertThat(stored.get("anonymized")).isEqualTo(false);

    Map<String, Object> untouchedOther =
        jdbcTemplate.queryForMap(
            "select last_name, first_name, email, phone from persons where id = ?", other.id());
    assertThat(untouchedOther.get("last_name")).isEqualTo("Martin");
    assertThat(untouchedOther.get("first_name")).isEqualTo("Paul");
    assertThat(untouchedOther.get("email")).isEqualTo("paul.autre@example.test");
    assertThat(untouchedOther.get("phone")).isEqualTo("0700000000");

    List<Map<String, Object>> newAudit = auditEntriesAfter(beforeSequence);
    assertThat(newAudit).hasSize(1);
    Map<String, Object> audit = newAudit.get(0);
    assertThat(audit.get("event_type")).isEqualTo("PERSON_UPDATED");
    assertThat(audit.get("actor")).isEqualTo("subject-marie");
    assertThat(audit.get("person_pseudonym")).isEqualTo(expectedPseudonym(marie.id()));
    assertThat(audit.get("details_fields")).isEqualTo("lastName,firstName,birthDate,phone");
    assertThat((String) audit.get("details_text"))
        .doesNotContain("Dupont", "Marie", "Claire", "Martin", "0711223344", "0612345678");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();

    JsonNode auditPage =
        body(
            get(
                "/api/v1/audit-log?personId=" + marie.id() + "&eventType=PERSON_UPDATED",
                IDENTITY.validToken()));
    assertThat(auditPage.path("totalElements").asLong()).isEqualTo(1);
    JsonNode item = auditPage.path("items").get(0);
    assertThat(item.path("eventType").asString()).isEqualTo("PERSON_UPDATED");
    assertThat(item.path("personFirstName").asString()).isEqualTo("Claire");
    assertThat(item.path("personLastName").asString()).isEqualTo("Martin");
    assertThat(item.path("actorFirstName").asString()).isEqualTo("Claire");
    assertThat(item.path("actorLastName").asString()).isEqualTo("Martin");
  }

  @Test
  void treatsUnchangedUpdateAsNoOpWithoutWriteOrAudit() {
    Person marie =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "0612345678"));
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putMyPerson(
            """
            {"lastName":" Dupont ","firstName":"Marie","birthDate":"1990-05-12","phone":"  0612345678  "}
            """,
            IDENTITY.tokenFor("subject-marie"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(body(response).path("lastName").asString()).isEqualTo("Dupont");
    assertThat(body(response).path("phone").asString()).isEqualTo("0612345678");
    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
    Map<String, Object> stored =
        jdbcTemplate.queryForMap(
            "select last_name, first_name, phone from persons where id = ?", marie.id());
    assertThat(stored.get("last_name")).isEqualTo("Dupont");
    assertThat(stored.get("phone")).isEqualTo("0612345678");
  }

  @Test
  void clearsPhoneWhenAbsentNullOrEmptyAndAuditsPhoneField() {
    Person marie =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "0612345678"));
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    String token = IDENTITY.tokenFor("subject-marie");

    long beforeAbsent = maxAuditSequence();
    EntityExchangeResult<String> absent =
        putMyPerson(
            """
            {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12"}
            """,
            token);
    assertThat(absent.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(body(absent).path("phone").isNull()).isTrue();
    assertThat(storedPhone(marie.id())).isNull();
    assertThat(singleAuditFieldsAfter(beforeAbsent)).isEqualTo("phone");

    long beforeSet = maxAuditSequence();
    putMyPerson(
        """
        {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":"0711223344"}
        """,
        token);
    assertThat(storedPhone(marie.id())).isEqualTo("0711223344");
    assertThat(singleAuditFieldsAfter(beforeSet)).isEqualTo("phone");

    long beforeNull = maxAuditSequence();
    putMyPerson(
        """
        {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":null}
        """,
        token);
    assertThat(storedPhone(marie.id())).isNull();
    assertThat(singleAuditFieldsAfter(beforeNull)).isEqualTo("phone");

    putMyPerson(
        """
        {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":"0711223344"}
        """,
        token);
    long beforeEmpty = maxAuditSequence();
    putMyPerson(
        """
        {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":""}
        """,
        token);
    assertThat(storedPhone(marie.id())).isNull();
    assertThat(singleAuditFieldsAfter(beforeEmpty)).isEqualTo("phone");
  }

  @Test
  void returnsStableValidationCodesAndDoesNotWriteOrAudit() {
    Person marie =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "0612345678"));
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putMyPerson(
            """
            {"lastName":"   ","firstName":"%s","birthDate":"1990-05-12","phone":"%s"}
            """
                .formatted("a".repeat(201), "0".repeat(41)),
            IDENTITY.tokenFor("subject-marie"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    JsonNode error = body(response);
    assertThat(error.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(error))
        .containsExactlyInAnyOrder(
            tuple("lastName", "REQUIRED"),
            tuple("firstName", "TOO_LONG"),
            tuple("phone", "TOO_LONG"));

    EntityExchangeResult<String> invalidPhone =
        putMyPerson(
            """
            {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":"+213 6 552233446699888998888"}
            """,
            IDENTITY.tokenFor("subject-marie"));
    assertThat(invalidPhone.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(invalidPhone).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(body(invalidPhone)))
        .containsExactly(tuple("phone", "INVALID_PHONE"));
    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
    Map<String, Object> stored =
        jdbcTemplate.queryForMap(
            "select last_name, first_name, phone from persons where id = ?", marie.id());
    assertThat(stored.get("last_name")).isEqualTo("Dupont");
    assertThat(stored.get("first_name")).isEqualTo("Marie");
    assertThat(stored.get("phone")).isEqualTo("0612345678");
  }

  @Test
  void updatesOnlyBirthDateAndAuditsBirthDateField() {
    Person marie =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "0612345678"));
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putMyPerson(
            """
            {"lastName":"Dupont","firstName":"Marie","birthDate":"1991-06-15","phone":"0612345678"}
            """,
            IDENTITY.tokenFor("subject-marie"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    JsonNode updated = body(response);
    assertThat(updated.path("birthDate").asString()).isEqualTo("1991-06-15");
    assertThat(updated.path("email").asString()).isEqualTo("marie.profil@example.test");
    assertThat(storedBirthDate(marie.id())).isEqualTo("1991-06-15");
    assertThat(singleAuditFieldsAfter(beforeSequence)).isEqualTo("birthDate");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void returnsBirthDateValidationCodesAndInvalidRequestWithoutWriteOrAudit() {
    Person marie =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "0612345678"));
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long beforeSequence = maxAuditSequence();
    String token = IDENTITY.tokenFor("subject-marie");

    EntityExchangeResult<String> missing =
        putMyPerson(
            """
            {"lastName":"Martin","firstName":"Claire","phone":null}
            """,
            token);
    assertThat(missing.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(missing).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(body(missing))).containsExactly(tuple("birthDate", "REQUIRED"));

    EntityExchangeResult<String> future =
        putMyPerson(
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"2999-01-01","phone":null}
            """,
            token);
    assertThat(future.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(future).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(body(future)))
        .containsExactly(tuple("birthDate", "INVALID_BIRTH_DATE"));

    EntityExchangeResult<String> malformed =
        putMyPerson(
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"2000-13-40","phone":null}
            """,
            token);
    assertThat(malformed.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformed).path("code").asString()).isEqualTo("INVALID_REQUEST");

    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
    assertThat(storedBirthDate(marie.id())).isEqualTo("1990-05-12");
  }

  @Test
  void returnsInvalidRequestForMalformedBody() {
    Person marie =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "0612345678"));
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> malformed = putMyPerson("{", IDENTITY.tokenFor("subject-marie"));
    EntityExchangeResult<String> wrongType =
        putMyPerson(
            """
            {"lastName":{"invalide":true},"firstName":"Marie","birthDate":"1990-05-12","phone":null}
            """,
            IDENTITY.tokenFor("subject-marie"));

    assertThat(malformed.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformed).path("code").asString()).isEqualTo("INVALID_REQUEST");
    assertThat(wrongType.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(wrongType).path("code").asString()).isEqualTo("INVALID_REQUEST");
    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
  }

  @Test
  void rejectsUnauthenticatedSelfServiceRequests() {
    client
        .put()
        .uri("/api/v1/me/person")
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":null}
            """)
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client
        .put()
        .uri("/api/v1/me/person")
        .header(HttpHeaders.AUTHORIZATION, "Bearer jeton-invalide")
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":null}
            """)
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client.get().uri("/api/v1/me").exchange().expectStatus().isUnauthorized();
  }

  @Test
  void deniesDisabledAccountAndAuditsAccessDenied() {
    Person marie =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "0612345678"));
    UserAccount account = createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    jdbcTemplate.update("update user_accounts set status = 'DISABLED' where id = ?", account.id());
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putMyPerson(
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """,
            IDENTITY.tokenFor("subject-marie"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(response).path("code").asString()).isEqualTo("ACCESS_DENIED");
    List<Map<String, Object>> newAudit = auditEntriesAfter(beforeSequence);
    assertThat(newAudit).hasSize(1);
    assertThat(newAudit.get(0).get("event_type")).isEqualTo("ACCESS_DENIED");
    assertThat(newAudit.get(0).get("actor")).isEqualTo("subject-marie");
    assertThat(newAudit.get(0).get("details_reason")).isEqualTo("ACCOUNT_DISABLED");
    assertThat(personRepository.findById(marie.id()).orElseThrow().lastName()).isEqualTo("Dupont");
  }

  @Test
  void returnsAccountNotFoundWhenSubjectHasNoAccount() {
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putMyPerson(
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """,
            IDENTITY.tokenFor("subject-sans-compte"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(body(response).path("code").asString()).isEqualTo("ACCOUNT_NOT_FOUND");
    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
  }

  @Test
  void refusesUpdateOfAnonymizedPersonWithoutWriteOrAudit() {
    Person marie =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.profil@example.test", "0612345678"));
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);

    EntityExchangeResult<String> anonymized =
        client
            .post()
            .uri("/api/v1/persons/{id}/anonymize", marie.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.validToken())
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    assertThat(anonymized.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(
            jdbcTemplate.queryForObject(
                "select anonymized from persons where id = ?", Boolean.class, marie.id()))
        .isTrue();
    Person anonymizedPerson = personRepository.findById(marie.id()).orElseThrow();
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putMyPerson(
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":"0612345678"}
            """,
            IDENTITY.tokenFor("subject-marie"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_ANONYMIZED");
    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
    Person stored = personRepository.findById(marie.id()).orElseThrow();
    assertThat(stored.lastName()).isEqualTo(anonymizedPerson.lastName());
    assertThat(stored.firstName()).isEqualTo(anonymizedPerson.firstName());
    assertThat(stored.email()).isEqualTo(anonymizedPerson.email());
    assertThat(stored.phone()).isNull();
    assertThat(stored.anonymized()).isTrue();
  }

  @Test
  void exposesProfileAndUpdateOperationsInRuntimeOpenApiDocument() {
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
    JsonNode me = document.path("paths").path("/api/v1/me").path("get");
    JsonNode update = document.path("paths").path("/api/v1/me/person").path("put");
    assertThat(me.path("operationId").asString()).isEqualTo("getMyProfile");
    assertThat(me.path("responses").has("401")).isTrue();
    assertThat(update.path("operationId").asString()).isEqualTo("updateMyPerson");
    assertThat(
            update
                .path("requestBody")
                .path("content")
                .path("application/json")
                .path("schema")
                .path("$ref")
                .asString())
        .endsWith("UpdateMyPersonRequest");
    for (String status : List.of("200", "400", "401", "403", "404", "409")) {
      assertThat(update.path("responses").has(status)).as("response %s", status).isTrue();
    }
    JsonNode schemas = document.path("components").path("schemas");
    assertThat(schemas.has("UpdateMyPersonRequest")).isTrue();
    assertThat(schemas.path("UpdateMyPersonRequest").path("properties").has("phone")).isTrue();
    assertThat(schemas.path("UpdateMyPersonRequest").path("properties").has("birthDate")).isTrue();
    assertThat(schemas.path("UpdateMyPersonRequest").path("required").toString())
        .contains("\"lastName\"", "\"firstName\"", "\"birthDate\"");
    assertThat(schemas.path("MyProfileResponse").path("properties").has("phone")).isTrue();
    assertThat(schemas.path("ApiError").path("properties").path("code").path("enum").toString())
        .contains("PERSON_ANONYMIZED");
  }

  private UserAccount createActiveAccount(UUID personId, String subject, String profile) {
    return userAccountRepository.save(
        UserAccount.create(personId, subject, Set.of(profile)).acceptInvitation());
  }

  private EntityExchangeResult<String> getMe(String token) {
    return get("/api/v1/me", token);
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

  private EntityExchangeResult<String> putMyPerson(String body, String token) {
    return client
        .put()
        .uri("/api/v1/me/person")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectBody(String.class)
        .returnResult();
  }

  private String storedPhone(UUID personId) {
    return jdbcTemplate.queryForObject(
        "select phone from persons where id = ?", String.class, personId);
  }

  private String storedBirthDate(UUID personId) {
    return jdbcTemplate.queryForObject(
        "select birth_date from persons where id = ?", String.class, personId);
  }

  private long maxAuditSequence() {
    Long value =
        jdbcTemplate.queryForObject(
            "select coalesce(max(sequence), 0) from audit_logs", Long.class);
    return value == null ? 0L : value;
  }

  private List<Map<String, Object>> auditEntriesAfter(long sequence) {
    return jdbcTemplate.queryForList(
        """
        select sequence, actor, event_type, person_pseudonym,
               details->>'fields' as details_fields,
               details->>'reason' as details_reason,
               details::text as details_text
        from audit_logs
        where sequence > ?
        order by sequence
        """,
        sequence);
  }

  private String singleAuditFieldsAfter(long sequence) {
    List<Map<String, Object>> entries = auditEntriesAfter(sequence);
    assertThat(entries).hasSize(1);
    assertThat(entries.get(0).get("event_type")).isEqualTo("PERSON_UPDATED");
    return (String) entries.get(0).get("details_fields");
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }

  private static List<org.assertj.core.groups.Tuple> fieldErrorCodes(JsonNode error) {
    List<org.assertj.core.groups.Tuple> errors = new ArrayList<>();
    for (JsonNode detail : error.path("details")) {
      errors.add(tuple(detail.path("field").asString(), detail.path("code").asString()));
    }
    return errors;
  }

  private static String expectedPseudonym(UUID personId) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(PSEUDONYM_KEY.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of()
          .formatHex(mac.doFinal(personId.toString().getBytes(StandardCharsets.UTF_8)));
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }
}
