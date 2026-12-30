package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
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
class PersonAdministrationUpdateIntegrationTest extends SharedIntegrationTest {

  private static final String PSEUDONYM_KEY = SharedTestInfrastructure.PSEUDONYM_KEY;
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);

  private static final UUID ADMIN_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000801");
  private static final UUID ADMIN_ACCOUNT_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000802");
  private static final String ADMIN_SUBJECT = "unify-user";

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PersonRepository personRepository;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private AuditLogRepository auditLogRepository;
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
        "administrateur.modification@example.test");
    jdbcTemplate.update(
        "insert into user_accounts (id, person_id, subject, status, invitation_status)"
            + " values (?, ?, ?, ?, ?)",
        ADMIN_ACCOUNT_ID,
        ADMIN_PERSON_ID,
        ADMIN_SUBJECT,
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
  void migratesPersonUpdatePermissionSeedForAdministratorOnly() {
    Integer applied =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '16' and success = true",
            Integer.class);
    List<Map<String, Object>> seededUpdate =
        jdbcTemplate.queryForList(
            """
            select profile, module, feature, action from profile_permissions
            where module = 'person' and feature = 'person' and action = 'UPDATE'
            """);
    Integer nonAdministratorPermissions =
        jdbcTemplate.queryForObject(
            "select count(*) from profile_permissions where profile <> 'ADMINISTRATEUR'",
            Integer.class);

    assertThat(applied).isEqualTo(1);
    assertThat(seededUpdate)
        .hasSize(1)
        .allSatisfy(row -> {
          assertThat(row.get("profile")).isEqualTo("ADMINISTRATEUR");
          assertThat(row.get("module")).isEqualTo("person");
          assertThat(row.get("feature")).isEqualTo("person");
          assertThat(row.get("action")).isEqualTo("UPDATE");
        });
    assertThat(nonAdministratorPermissions).isZero();
  }

  @Test
  void administratorUpdatesEditableFieldsIncludingBirthDatePersistsAndAuditsFieldNamesOnly() {
    Person target =
        personRepository.save(
            Person.create("Dupont", "Marie", BIRTH_DATE, "marie.cible@example.test", "0612345678"));
    UserAccount targetAccount =
        userAccountRepository.save(
            UserAccount.create(target.id(), "subject-marie", Set.of(Profile.INTERVENANT))
                .acceptInvitation());
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putPerson(
            target.id(),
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
                .formatted(UUID.randomUUID(), UUID.randomUUID()),
            IDENTITY.validToken());

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    JsonNode updated = body(response);
    assertThat(updated.path("id").asString()).isEqualTo(target.id().toString());
    assertThat(updated.path("lastName").asString()).isEqualTo("Martin");
    assertThat(updated.path("firstName").asString()).isEqualTo("Claire");
    assertThat(updated.path("birthDate").asString()).isEqualTo("2000-01-01");
    assertThat(updated.path("email").asString()).isEqualTo("marie.cible@example.test");
    assertThat(updated.path("phone").asString()).isEqualTo("0711223344");

    JsonNode fetched = body(get("/api/v1/persons/" + target.id(), IDENTITY.validToken()));
    assertThat(fetched).isEqualTo(updated);

    Map<String, Object> stored =
        jdbcTemplate.queryForMap(
            "select last_name, first_name, birth_date, email, phone, anonymized"
                + " from persons where id = ?",
            target.id());
    assertThat(stored.get("last_name")).isEqualTo("Martin");
    assertThat(stored.get("first_name")).isEqualTo("Claire");
    assertThat(stored.get("birth_date").toString()).isEqualTo("2000-01-01");
    assertThat(stored.get("email")).isEqualTo("marie.cible@example.test");
    assertThat(stored.get("phone")).isEqualTo("0711223344");
    assertThat(stored.get("anonymized")).isEqualTo(false);

    Map<String, Object> account =
        jdbcTemplate.queryForMap(
            "select person_id, subject, status, invitation_status from user_accounts where id = ?",
            targetAccount.id());
    assertThat(account.get("person_id")).isEqualTo(target.id());
    assertThat(account.get("subject")).isEqualTo("subject-marie");
    assertThat(account.get("status")).isEqualTo("ACTIVE");
    assertThat(account.get("invitation_status")).isEqualTo("ACCEPTED");
    List<String> profileRows =
        jdbcTemplate.queryForList(
            "select profile from user_account_profiles where user_account_id = ? order by profile",
            String.class,
            targetAccount.id());
    assertThat(profileRows).containsExactly("ELEVE_ADHERENT", "INTERVENANT");

    List<Map<String, Object>> newAudit = auditEntriesAfter(beforeSequence);
    assertThat(newAudit).hasSize(1);
    Map<String, Object> audit = newAudit.get(0);
    assertThat(audit.get("event_type")).isEqualTo("PERSON_UPDATED");
    assertThat(audit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.get("person_pseudonym")).isEqualTo(expectedPseudonym(target.id()));
    assertThat(audit.get("details_fields")).isEqualTo("lastName,firstName,birthDate,phone");
    assertThat((String) audit.get("details_text"))
        .doesNotContain("Dupont", "Marie", "Claire", "Martin", "0711223344", "0612345678");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();

    JsonNode auditPage =
        body(
            get(
                "/api/v1/audit-log?personId=" + target.id() + "&eventType=PERSON_UPDATED",
                IDENTITY.validToken()));
    assertThat(auditPage.path("totalElements").asLong()).isEqualTo(1);
    JsonNode item = auditPage.path("items").get(0);
    assertThat(item.path("eventType").asString()).isEqualTo("PERSON_UPDATED");
    assertThat(item.path("personFirstName").asString()).isEqualTo("Claire");
    assertThat(item.path("personLastName").asString()).isEqualTo("Martin");
  }

  @Test
  void treatsUnchangedUpdateAsNoOpWithoutWriteOrAudit() {
    Person target =
        personRepository.save(
            Person.create("Dupont", "Marie", BIRTH_DATE, "marie.cible@example.test", "0612345678"));
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putPerson(
            target.id(),
            """
            {"lastName":" Dupont ","firstName":"Marie","birthDate":"1990-05-12","phone":"  0612345678  "}
            """,
            IDENTITY.validToken());

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(body(response).path("lastName").asString()).isEqualTo("Dupont");
    assertThat(body(response).path("phone").asString()).isEqualTo("0612345678");
    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
    Person stored = personRepository.findById(target.id()).orElseThrow();
    assertThat(stored.lastName()).isEqualTo("Dupont");
    assertThat(stored.phone()).isEqualTo("0612345678");
  }

  @Test
  void clearsPhoneWhenAbsentNullOrEmptyAndAuditsPhoneField() {
    Person target =
        personRepository.save(
            Person.create("Dupont", "Marie", BIRTH_DATE, "marie.cible@example.test", "0612345678"));

    long beforeAbsent = maxAuditSequence();
    EntityExchangeResult<String> absent =
        putPerson(
            target.id(),
            """
            {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12"}
            """,
            IDENTITY.validToken());
    assertThat(absent.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(body(absent).path("phone").isNull()).isTrue();
    assertThat(storedPhone(target.id())).isNull();
    assertThat(singleAuditFieldsAfter(beforeAbsent)).isEqualTo("phone");

    long beforeSet = maxAuditSequence();
    putPerson(
        target.id(),
        """
        {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":"0711223344"}
        """,
        IDENTITY.validToken());
    assertThat(storedPhone(target.id())).isEqualTo("0711223344");
    assertThat(singleAuditFieldsAfter(beforeSet)).isEqualTo("phone");

    long beforeNull = maxAuditSequence();
    putPerson(
        target.id(),
        """
        {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":null}
        """,
        IDENTITY.validToken());
    assertThat(storedPhone(target.id())).isNull();
    assertThat(singleAuditFieldsAfter(beforeNull)).isEqualTo("phone");

    putPerson(
        target.id(),
        """
        {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":"0711223344"}
        """,
        IDENTITY.validToken());
    long beforeEmpty = maxAuditSequence();
    putPerson(
        target.id(),
        """
        {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":""}
        """,
        IDENTITY.validToken());
    assertThat(storedPhone(target.id())).isNull();
    assertThat(singleAuditFieldsAfter(beforeEmpty)).isEqualTo("phone");
  }

  @Test
  void returnsStableValidationCodesAndMalformedInputWithoutWriteOrAudit() {
    Person target =
        personRepository.save(
            Person.create("Dupont", "Marie", BIRTH_DATE, "marie.cible@example.test", "0612345678"));
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> validation =
        putPerson(
            target.id(),
            """
            {"lastName":"   ","firstName":"%s","birthDate":"1990-05-12","phone":"%s"}
            """
                .formatted("a".repeat(201), "0".repeat(41)),
            IDENTITY.validToken());
    assertThat(validation.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    JsonNode error = body(validation);
    assertThat(error.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(error))
        .containsExactlyInAnyOrder(
            tuple("lastName", "REQUIRED"),
            tuple("firstName", "TOO_LONG"),
            tuple("phone", "TOO_LONG"));

    EntityExchangeResult<String> invalidPhone =
        putPerson(
            target.id(),
            """
            {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":"+213 6 552233446699888998888"}
            """,
            IDENTITY.validToken());
    assertThat(invalidPhone.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(invalidPhone).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(body(invalidPhone)))
        .containsExactly(tuple("phone", "INVALID_PHONE"));

    EntityExchangeResult<String> malformedBody = putPerson(target.id(), "{", IDENTITY.validToken());
    assertThat(malformedBody.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformedBody).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> wrongType =
        putPerson(
            target.id(),
            """
            {"lastName":{"invalide":true},"firstName":"Marie","birthDate":"1990-05-12","phone":null}
            """,
            IDENTITY.validToken());
    assertThat(wrongType.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(wrongType).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> malformedId =
        put(
            "/api/v1/persons/pas-un-uuid",
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """,
            IDENTITY.validToken());
    assertThat(malformedId.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformedId).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> unknown =
        putPerson(
            UUID.randomUUID(),
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """,
            IDENTITY.validToken());
    assertThat(unknown.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(body(unknown).path("code").asString()).isEqualTo("PERSON_NOT_FOUND");

    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
    Person stored = personRepository.findById(target.id()).orElseThrow();
    assertThat(stored.lastName()).isEqualTo("Dupont");
    assertThat(stored.firstName()).isEqualTo("Marie");
    assertThat(stored.phone()).isEqualTo("0612345678");
  }

  @Test
  void administratorUpdatesOnlyBirthDateAndAuditsBirthDateField() {
    Person target =
        personRepository.save(
            Person.create("Dupont", "Marie", BIRTH_DATE, "marie.cible@example.test", "0612345678"));
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putPerson(
            target.id(),
            """
            {"lastName":"Dupont","firstName":"Marie","birthDate":"1991-06-15","phone":"0612345678"}
            """,
            IDENTITY.validToken());

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(body(response).path("birthDate").asString()).isEqualTo("1991-06-15");
    assertThat(body(response).path("email").asString()).isEqualTo("marie.cible@example.test");
    assertThat(storedBirthDate(target.id())).isEqualTo("1991-06-15");
    assertThat(singleAuditFieldsAfter(beforeSequence)).isEqualTo("birthDate");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void returnsBirthDateValidationCodesAndInvalidRequestWithoutWriteOrAudit() {
    Person target =
        personRepository.save(
            Person.create("Dupont", "Marie", BIRTH_DATE, "marie.cible@example.test", "0612345678"));
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> missing =
        putPerson(
            target.id(),
            """
            {"lastName":"Martin","firstName":"Claire","phone":null}
            """,
            IDENTITY.validToken());
    assertThat(missing.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(missing).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(body(missing))).containsExactly(tuple("birthDate", "REQUIRED"));

    EntityExchangeResult<String> future =
        putPerson(
            target.id(),
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"2999-01-01","phone":null}
            """,
            IDENTITY.validToken());
    assertThat(future.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(future).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(body(future)))
        .containsExactly(tuple("birthDate", "INVALID_BIRTH_DATE"));

    EntityExchangeResult<String> malformed =
        putPerson(
            target.id(),
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"2000-13-40","phone":null}
            """,
            IDENTITY.validToken());
    assertThat(malformed.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformed).path("code").asString()).isEqualTo("INVALID_REQUEST");

    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
    assertThat(storedBirthDate(target.id())).isEqualTo("1990-05-12");
  }

  @Test
  void refusesUpdateOfAnonymizedPersonWithoutWriteOrAudit() {
    Person target =
        personRepository.save(
            Person.create("Dupont", "Marie", BIRTH_DATE, "marie.cible@example.test", "0612345678"));
    EntityExchangeResult<String> anonymized =
        client
            .post()
            .uri("/api/v1/persons/{id}/anonymize", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.validToken())
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    assertThat(anonymized.getStatus()).isEqualTo(HttpStatus.OK);
    Person storedAnonymized = personRepository.findById(target.id()).orElseThrow();
    assertThat(storedAnonymized.anonymized()).isTrue();
    long beforeSequence = maxAuditSequence();

    EntityExchangeResult<String> response =
        putPerson(
            target.id(),
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":"0612345678"}
            """,
            IDENTITY.validToken());

    assertThat(response.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_ANONYMIZED");
    assertThat(auditEntriesAfter(beforeSequence)).isEmpty();
    Person stored = personRepository.findById(target.id()).orElseThrow();
    assertThat(stored.lastName()).isEqualTo(storedAnonymized.lastName());
    assertThat(stored.firstName()).isEqualTo(storedAnonymized.firstName());
    assertThat(stored.email()).isEqualTo(storedAnonymized.email());
    assertThat(stored.phone()).isNull();
    assertThat(stored.anonymized()).isTrue();
  }

  @Test
  void deniesNonAdministratorAndDisabledOrUnknownAccountsAndRequiresToken() {
    Person target =
        personRepository.save(
            Person.create("Dupont", "Marie", BIRTH_DATE, "marie.cible@example.test", "0612345678"));
    UserAccount intervenantAccount =
        userAccountRepository.save(
            UserAccount.create(target.id(), "subject-intervenant", Set.of(Profile.INTERVENANT))
                .acceptInvitation());
    String intervenantToken = IDENTITY.tokenFor("subject-intervenant");

    EntityExchangeResult<String> forbidden =
        putPerson(
            target.id(),
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """,
            intervenantToken);
    assertThat(forbidden.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(forbidden).path("code").asString()).isEqualTo("ACCESS_DENIED");
    assertThat(personRepository.findById(target.id()).orElseThrow().lastName()).isEqualTo("Dupont");

    jdbcTemplate.update(
        "update user_accounts set status = 'DISABLED' where id = ?", ADMIN_ACCOUNT_ID);
    long beforeDisabled = maxAuditSequence();
    EntityExchangeResult<String> disabled =
        putPerson(
            target.id(),
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """,
            IDENTITY.validToken());
    assertThat(disabled.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(disabled).path("code").asString()).isEqualTo("ACCESS_DENIED");
    List<Map<String, Object>> disabledAudit = auditEntriesAfter(beforeDisabled);
    assertThat(disabledAudit).hasSize(1);
    assertThat(disabledAudit.get(0).get("event_type")).isEqualTo("ACCESS_DENIED");
    assertThat(disabledAudit.get(0).get("details_reason")).isEqualTo("ACCOUNT_DISABLED");
    assertThat(personRepository.findById(target.id()).orElseThrow().lastName()).isEqualTo("Dupont");
    jdbcTemplate.update(
        "update user_accounts set status = 'ACTIVE' where id = ?", ADMIN_ACCOUNT_ID);

    EntityExchangeResult<String> unknownAccount =
        putPerson(
            target.id(),
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """,
            IDENTITY.tokenFor("subject-sans-compte"));
    assertThat(unknownAccount.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(unknownAccount).path("code").asString()).isEqualTo("ACCESS_DENIED");

    client
        .put()
        .uri("/api/v1/persons/{id}", target.id())
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """)
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client
        .put()
        .uri("/api/v1/persons/{id}", target.id())
        .header(HttpHeaders.AUTHORIZATION, "Bearer jeton-invalide")
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """)
        .exchange()
        .expectStatus()
        .isUnauthorized();

    assertThat(personRepository.findById(target.id()).orElseThrow().lastName()).isEqualTo("Dupont");
    assertThat(intervenantAccount.profiles()).contains(Profile.INTERVENANT);
  }

  @Test
  void matrixGrantAndRevokeOfPersonUpdatePermissionGovernsEndpointWithHistoryAndAudit() {
    Person target =
        personRepository.save(
            Person.create("Dupont", "Marie", BIRTH_DATE, "marie.cible@example.test", "0612345678"));
    userAccountRepository.save(
        UserAccount.create(target.id(), "subject-intervenant", Set.of(Profile.INTERVENANT))
            .acceptInvitation());
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String intervenantToken = IDENTITY.tokenFor("subject-intervenant");

    EntityExchangeResult<String> deniedBeforeGrant =
        putPerson(
            target.id(),
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """,
            intervenantToken);
    assertThat(deniedBeforeGrant.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(deniedBeforeGrant).path("code").asString()).isEqualTo("ACCESS_DENIED");

    long beforeGrant = maxAuditSequence();
    EntityExchangeResult<String> granted =
        client
            .post()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"module": "person", "feature": "person", "action": "UPDATE"}
                """)
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(granted).path("profile").asString()).isEqualTo("INTERVENANT");
    Entry grantAudit = singleAuditEntryAfter(beforeGrant);
    assertThat(grantAudit.eventType()).isEqualTo(AuditEventType.PERMISSION_MATRIX_UPDATED);
    assertThat(grantAudit.details()).containsEntry("permission", "person/person/UPDATE");

    EntityExchangeResult<String> updatedByIntervenant =
        putPerson(
            target.id(),
            """
            {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
            """,
            intervenantToken);
    assertThat(updatedByIntervenant.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(body(updatedByIntervenant).path("lastName").asString()).isEqualTo("Martin");

    JsonNode historyAfterGrant =
        body(get("/api/v1/permission-matrix/history?page=0&size=20", adminToken));
    assertThat(historyAfterGrant.path("totalElements").asLong()).isEqualTo(1);
    JsonNode grantedChange = historyAfterGrant.path("items").get(0);
    assertThat(grantedChange.path("profile").asString()).isEqualTo("INTERVENANT");
    assertThat(grantedChange.path("permission").path("module").asString()).isEqualTo("person");
    assertThat(grantedChange.path("permission").path("feature").asString()).isEqualTo("person");
    assertThat(grantedChange.path("permission").path("action").asString()).isEqualTo("UPDATE");
    assertThat(grantedChange.path("permission").path("removable").asBoolean()).isTrue();
    assertThat(grantedChange.path("grantedBefore").asBoolean()).isFalse();
    assertThat(grantedChange.path("grantedAfter").asBoolean()).isTrue();

    long beforeRevoke = maxAuditSequence();
    client
        .delete()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/UPDATE")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .exchange()
        .expectStatus()
        .isOk();
    Entry revokeAudit = singleAuditEntryAfter(beforeRevoke);
    assertThat(revokeAudit.eventType()).isEqualTo(AuditEventType.PERMISSION_MATRIX_UPDATED);
    assertThat(revokeAudit.details())
        .containsEntry("permission", "person/person/UPDATE")
        .containsEntry("change", "REVOKED");

    EntityExchangeResult<String> deniedAfterRevoke =
        putPerson(
            target.id(),
            """
            {"lastName":"Autre","firstName":"Nom","birthDate":"1990-05-12","phone":null}
            """,
            intervenantToken);
    assertThat(deniedAfterRevoke.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(deniedAfterRevoke).path("code").asString()).isEqualTo("ACCESS_DENIED");
    assertThat(personRepository.findById(target.id()).orElseThrow().lastName()).isEqualTo("Martin");

    JsonNode historyAfterRevoke =
        body(get("/api/v1/permission-matrix/history?page=0&size=20", adminToken));
    assertThat(historyAfterRevoke.path("totalElements").asLong()).isEqualTo(2);
    assertThat(historyAfterRevoke.path("items").get(0).path("grantedAfter").asBoolean()).isFalse();
  }

  @Test
  void exposesAdministratorUpdateOperationInRuntimeOpenApiDocument() {
    JsonNode document =
        body(
            client
                .get()
                .uri("/v3/api-docs")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    JsonNode put = document.path("paths").path("/api/v1/persons/{id}").path("put");
    assertThat(put.path("operationId").asString()).isEqualTo("updatePerson");
    assertThat(
            put.path("requestBody")
                .path("content")
                .path("application/json")
                .path("schema")
                .path("$ref")
                .asString())
        .endsWith("UpdatePersonRequest");
    for (String status : List.of("200", "400", "401", "403", "404", "409")) {
      assertThat(put.path("responses").has(status)).as("response %s", status).isTrue();
    }
    JsonNode updateSchema = document.path("components").path("schemas").path("UpdatePersonRequest");
    assertThat(updateSchema.path("properties").has("lastName")).isTrue();
    assertThat(updateSchema.path("properties").has("firstName")).isTrue();
    assertThat(updateSchema.path("properties").has("birthDate")).isTrue();
    assertThat(updateSchema.path("properties").has("phone")).isTrue();
    assertThat(updateSchema.path("required").toString())
        .contains("\"lastName\"", "\"firstName\"", "\"birthDate\"");
  }

  private EntityExchangeResult<String> putPerson(UUID personId, String body, String token) {
    return put("/api/v1/persons/" + personId, body, token);
  }

  private EntityExchangeResult<String> put(String uri, String body, String token) {
    return client
        .put()
        .uri(uri)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectBody(String.class)
        .returnResult();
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

  private String storedBirthDate(UUID personId) {
    return jdbcTemplate.queryForObject(
        "select birth_date from persons where id = ?", String.class, personId);
  }

  private String storedPhone(UUID personId) {
    return jdbcTemplate.queryForObject(
        "select phone from persons where id = ?", String.class, personId);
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

  private Entry singleAuditEntryAfter(long sequence) {
    List<AuditEntry> entries =
        auditLogRepository.findAllOrderedBySequence().stream()
            .filter(entry -> entry.sequence() > sequence)
            .toList();
    assertThat(entries).hasSize(1);
    AuditEntry entry = entries.get(0);
    return new Entry(entry.eventType(), entry.details());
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

  record Entry(AuditEventType eventType, Map<String, String> details) {}
}
