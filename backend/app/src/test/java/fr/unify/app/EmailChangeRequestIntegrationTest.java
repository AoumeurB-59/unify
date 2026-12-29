package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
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
class EmailChangeRequestIntegrationTest extends SharedIntegrationTest {

  private static final String PSEUDONYM_KEY = SharedTestInfrastructure.PSEUDONYM_KEY;
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final KeycloakAdminStub KEYCLOAK = SharedTestInfrastructure.KEYCLOAK;
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final String ADMIN_SUBJECT = "unify-user";

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PersonRepository personRepository;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private IdentityProviderPort identityProvider;
  @Autowired private VerifyAuditChainUseCase verifyAuditChainUseCase;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    SharedTestInfrastructure.resetState();
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
  }

  @Test
  void migratesEmailChangeTableConstraintsIndexesAuditEventsAndAddsNoPermission() {
    Integer migration =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '17' and success = true",
            Integer.class);
    Integer languageMigration =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '21' and success = true",
            Integer.class);
    String languageConstraint =
        jdbcTemplate.queryForObject(
            """
            select pg_get_constraintdef(c.oid)
            from pg_constraint c join pg_class t on t.oid = c.conrelid
            where t.relname = 'email_change_requests'
              and c.conname = 'ck_email_change_requests_language'
            """,
            String.class);
    List<String> columns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'email_change_requests'
            order by ordinal_position
            """,
            String.class);
    List<String> constraints =
        jdbcTemplate.queryForList(
            """
            select conname from pg_constraint
            where conrelid = 'email_change_requests'::regclass
            order by conname
            """,
            String.class);
    List<String> indexes =
        jdbcTemplate.queryForList(
            """
            select indexname from pg_indexes
            where schemaname = 'public' and tablename = 'email_change_requests'
            order by indexname
            """,
            String.class);
    String auditConstraint =
        jdbcTemplate.queryForObject(
            """
            select pg_get_constraintdef(c.oid)
            from pg_constraint c join pg_class t on t.oid = c.conrelid
            where t.relname = 'audit_logs' and c.conname = 'ck_audit_logs_event_type'
            """,
            String.class);
    List<Map<String, Object>> permissions =
        jdbcTemplate.queryForList(
            "select profile, module, feature, action from profile_permissions");
    Integer permissionCount =
        jdbcTemplate.queryForObject("select count(*) from profile_permissions", Integer.class);

    assertThat(migration).isEqualTo(1);
    assertThat(languageMigration).isEqualTo(1);
    assertThat(languageConstraint).contains("'fr'", "'ar'", "'en'");
    assertThat(columns)
        .containsExactly(
            "id",
            "person_id",
            "new_email",
            "language",
            "requested_by",
            "channel",
            "token_hash",
            "created_at",
            "expires_at");
    assertThat(constraints)
        .contains(
            "uq_email_change_requests_person_id",
            "uq_email_change_requests_new_email",
            "ck_email_change_requests_new_email_normalized",
            "ck_email_change_requests_language",
            "ck_email_change_requests_channel",
            "ck_email_change_requests_token_hash_format",
            "ck_email_change_requests_expires_after_created");
    assertThat(indexes)
        .contains("ix_email_change_requests_token_hash", "ix_email_change_requests_expires_at");
    assertThat(auditConstraint)
        .contains("PERSON_EMAIL_CHANGE_REQUESTED", "PERSON_EMAIL_CHANGE_CANCELLED");
    assertThat(permissionCount).isEqualTo(13);
    assertThat(permissions)
        .noneMatch(row ->
            String.valueOf(row.get("feature")).contains("email")
                || String.valueOf(row.get("module")).contains("email"));
  }

  @Test
  void requestsEmailChangePersistsNormalizedRequestOutboxJobsAndAudit() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long beforeAudit = maxAuditSequence();
    Instant before = Instant.now();

    EntityExchangeResult<String> response =
        requestEmail(
            """
            {"email":"  Nouvelle.Adresse@Example.TEST "}
            """,
            IDENTITY.tokenFor("subject-marie"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.ACCEPTED);
    JsonNode body = body(response);
    assertThat(body.path("pendingEmail").asString()).isEqualTo("nouvelle.adresse@example.test");
    Instant expiresAt = Instant.parse(body.path("pendingEmailExpiresAt").asString());
    assertThat(expiresAt)
        .isAfterOrEqualTo(before.plus(Duration.ofHours(24)).minusSeconds(2))
        .isBeforeOrEqualTo(Instant.now().plus(Duration.ofHours(24)).plusSeconds(2));

    Map<String, Object> stored =
        jdbcTemplate.queryForMap(
            """
            select id, person_id, new_email, language, requested_by, channel, token_hash,
                   created_at, expires_at
            from email_change_requests where person_id = ?
            """,
            marie.id());
    assertThat(stored.get("new_email")).isEqualTo("nouvelle.adresse@example.test");
    assertThat(stored.get("language")).isEqualTo("fr");
    assertThat(stored.get("requested_by")).isEqualTo("subject-marie");
    assertThat(stored.get("channel")).isEqualTo("SELF_SERVICE");
    assertThat(stored.get("token_hash")).isNull();
    assertThat(
            Duration.between(
                ((java.sql.Timestamp) stored.get("created_at")).toInstant(),
                ((java.sql.Timestamp) stored.get("expires_at")).toInstant()))
        .isEqualTo(Duration.ofHours(24));
    UUID requestId = (UUID) stored.get("id");

    List<Map<String, Object>> jobs =
        jdbcTemplate.queryForList(
            "select type, idempotency_key, payload::text as payload from jobs order by type");
    assertThat(jobs)
        .extracting(row -> row.get("type"), row -> row.get("idempotency_key"))
        .containsExactlyInAnyOrder(
            tuple("EMAIL_CHANGE_NOTIFICATION", requestId.toString()),
            tuple("EMAIL_CHANGE_VERIFICATION", requestId.toString()));
    for (Map<String, Object> job : jobs) {
      String payload = (String) job.get("payload");
      assertThat(json.readTree(payload).path("requestId").asString())
          .isEqualTo(requestId.toString());
      assertThat(json.readTree(payload).size()).isEqualTo(1);
      assertThat(payload)
          .doesNotContain("nouvelle.adresse@example.test")
          .doesNotContain("marie.profil@example.test")
          .doesNotContain("token")
          .doesNotContain("subject-marie");
    }

    List<Map<String, Object>> audits = auditEntriesAfter(beforeAudit);
    assertThat(audits).hasSize(1);
    Map<String, Object> audit = audits.get(0);
    assertThat(audit.get("event_type")).isEqualTo("PERSON_EMAIL_CHANGE_REQUESTED");
    assertThat(audit.get("actor")).isEqualTo("subject-marie");
    assertThat(audit.get("person_pseudonym")).isEqualTo(expectedPseudonym(marie.id()));
    assertThat(audit.get("details_channel")).isEqualTo("SELF_SERVICE");
    assertThat((String) audit.get("details_text"))
        .doesNotContain("nouvelle.adresse@example.test")
        .doesNotContain("marie.profil@example.test");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();

    JsonNode profile = body(get("/api/v1/me", IDENTITY.tokenFor("subject-marie")));
    assertThat(profile.path("email").asString()).isEqualTo("marie.profil@example.test");
    assertThat(profile.path("pendingEmail").asString()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(profile.path("pendingEmailExpiresAt").asString()).isEqualTo(expiresAt.toString());

    JsonNode updatedProfile =
        body(
            putMyPerson(
                """
                {"lastName":"Dupont","firstName":"Marie","birthDate":"1990-05-12","phone":null}
                """,
                IDENTITY.tokenFor("subject-marie")));
    assertThat(updatedProfile.path("pendingEmail").asString())
        .isEqualTo("nouvelle.adresse@example.test");
    assertThat(updatedProfile.path("pendingEmailExpiresAt").asString())
        .isEqualTo(expiresAt.toString());
  }

  @Test
  void acceptsArabicLanguageAndExposesNullPendingFieldsWhenNoRequest() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);

    JsonNode before = body(get("/api/v1/me", IDENTITY.tokenFor("subject-marie")));
    assertThat(before.has("pendingEmail")).isTrue();
    assertThat(before.path("pendingEmail").isNull()).isTrue();
    assertThat(before.has("pendingEmailExpiresAt")).isTrue();
    assertThat(before.path("pendingEmailExpiresAt").isNull()).isTrue();

    EntityExchangeResult<String> response =
        requestEmail(
            """
            {"email":"nouvelle.ar@example.test","language":"ar"}
            """,
            IDENTITY.tokenFor("subject-marie"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(
            jdbcTemplate.queryForObject(
                "select language from email_change_requests where person_id = ?",
                String.class,
                marie.id()))
        .isEqualTo("ar");
  }

  @Test
  void acceptsEnglishLanguagePersistsItAndPublishesExistingMinimalOutboxJobs() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long beforeAudit = maxAuditSequence();

    EntityExchangeResult<String> response =
        requestEmail(
            """
            {"email":"nouvelle.en@example.test","language":"en"}
            """,
            IDENTITY.tokenFor("subject-marie"));

    assertThat(response.getStatus()).isEqualTo(HttpStatus.ACCEPTED);
    Map<String, Object> stored =
        jdbcTemplate.queryForMap(
            "select id, language, channel from email_change_requests where person_id = ?",
            marie.id());
    assertThat(stored.get("language")).isEqualTo("en");
    assertThat(stored.get("channel")).isEqualTo("SELF_SERVICE");
    UUID requestId = (UUID) stored.get("id");

    List<Map<String, Object>> jobs =
        jdbcTemplate.queryForList(
            "select type, idempotency_key, payload::text as payload from jobs order by type");
    assertThat(jobs)
        .extracting(row -> row.get("type"), row -> row.get("idempotency_key"))
        .containsExactlyInAnyOrder(
            tuple("EMAIL_CHANGE_NOTIFICATION", requestId.toString()),
            tuple("EMAIL_CHANGE_VERIFICATION", requestId.toString()));
    for (Map<String, Object> job : jobs) {
      String payload = (String) job.get("payload");
      assertThat(json.readTree(payload).path("requestId").asString())
          .isEqualTo(requestId.toString());
      assertThat(json.readTree(payload).size()).isEqualTo(1);
      assertThat(payload)
          .doesNotContain("nouvelle.en@example.test")
          .doesNotContain("marie.profil@example.test")
          .doesNotContain("en");
    }

    assertThat(auditEntriesAfter(beforeAudit))
        .extracting(row -> row.get("event_type"), row -> row.get("details_channel"))
        .containsExactly(tuple("PERSON_EMAIL_CHANGE_REQUESTED", "SELF_SERVICE"));
  }

  @Test
  void treatsSameEmailAsNoOpWithoutWriteJobOrAuditAndLeavesExistingPending() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long before = maxAuditSequence();

    EntityExchangeResult<String> same =
        requestEmail(
            """
            {"email":"  MARIE.PROFIL@Example.TEST "}
            """,
            IDENTITY.tokenFor("subject-marie"));
    assertThat(same.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(same.getResponseBody()).isNullOrEmpty();
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(countRows("jobs")).isZero();
    assertThat(auditEntriesAfter(before)).isEmpty();

    requestEmail(
        """
        {"email":"en.attente@example.test"}
        """,
        IDENTITY.tokenFor("subject-marie"));
    Map<String, Object> pendingBefore =
        jdbcTemplate.queryForMap(
            "select id, new_email, expires_at from email_change_requests where person_id = ?",
            marie.id());
    long beforeNoOp = maxAuditSequence();

    EntityExchangeResult<String> noOp =
        requestEmail(
            """
            {"email":"marie.profil@example.test"}
            """,
            IDENTITY.tokenFor("subject-marie"));

    assertThat(noOp.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    Map<String, Object> pendingAfter =
        jdbcTemplate.queryForMap(
            "select id, new_email, expires_at from email_change_requests where person_id = ?",
            marie.id());
    assertThat(pendingAfter).isEqualTo(pendingBefore);
    assertThat(countRows("jobs")).isEqualTo(2);
    assertThat(auditEntriesAfter(beforeNoOp)).isEmpty();
  }

  @Test
  void replacesPendingRequestOnResendWithoutSecondRequestedAuditThenAuditsTargetChange() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long before = maxAuditSequence();

    requestEmail(
        """
        {"email":"premiere@example.test","language":"fr"}
        """,
        IDENTITY.tokenFor("subject-marie"));
    UUID firstId =
        jdbcTemplate.queryForObject(
            "select id from email_change_requests where person_id = ?", UUID.class, marie.id());
    Instant firstExpires =
        jdbcTemplate
            .queryForObject(
                "select expires_at from email_change_requests where person_id = ?",
                java.sql.Timestamp.class,
                marie.id())
            .toInstant();

    EntityExchangeResult<String> resend =
        requestEmail(
            """
            {"email":"premiere@example.test","language":"ar"}
            """,
            IDENTITY.tokenFor("subject-marie"));
    assertThat(resend.getStatus()).isEqualTo(HttpStatus.ACCEPTED);
    Map<String, Object> secondRow =
        jdbcTemplate.queryForMap(
            "select id, new_email, language, expires_at from email_change_requests where person_id = ?",
            marie.id());
    UUID secondId = (UUID) secondRow.get("id");
    assertThat(secondId).isNotEqualTo(firstId);
    assertThat(countRows("email_change_requests")).isEqualTo(1);
    assertThat(secondRow.get("language")).isEqualTo("ar");
    assertThat(((java.sql.Timestamp) secondRow.get("expires_at")).toInstant())
        .isAfterOrEqualTo(firstExpires);
    assertThat(
            jdbcTemplate.queryForList(
                "select idempotency_key from jobs order by created_at", String.class))
        .contains(secondId.toString());
    assertThat(auditEntriesAfter(before))
        .extracting(row -> row.get("event_type"))
        .containsExactly("PERSON_EMAIL_CHANGE_REQUESTED");

    requestEmail(
        """
        {"email":"seconde@example.test"}
        """,
        IDENTITY.tokenFor("subject-marie"));

    assertThat(
            jdbcTemplate.queryForObject(
                "select new_email from email_change_requests where person_id = ?",
                String.class,
                marie.id()))
        .isEqualTo("seconde@example.test");
    assertThat(auditEntriesAfter(before))
        .extracting(row -> row.get("event_type"))
        .containsExactly("PERSON_EMAIL_CHANGE_REQUESTED", "PERSON_EMAIL_CHANGE_REQUESTED");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void cancelsPendingRequestIdempotentlyAndAuditsOnlyEffectiveCancellation() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    requestEmail(
        """
        {"email":"en.attente@example.test"}
        """,
        IDENTITY.tokenFor("subject-marie"));
    long beforeCancel = maxAuditSequence();

    EntityExchangeResult<String> cancelled = deleteEmail(IDENTITY.tokenFor("subject-marie"));
    assertThat(cancelled.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(countRows("email_change_requests")).isZero();
    List<Map<String, Object>> audits = auditEntriesAfter(beforeCancel);
    assertThat(audits).hasSize(1);
    assertThat(audits.get(0).get("event_type")).isEqualTo("PERSON_EMAIL_CHANGE_CANCELLED");
    assertThat(audits.get(0).get("actor")).isEqualTo("subject-marie");
    assertThat(audits.get(0).get("person_pseudonym")).isEqualTo(expectedPseudonym(marie.id()));
    assertThat(audits.get(0).get("details_channel")).isEqualTo("SELF_SERVICE");
    assertThat((String) audits.get(0).get("details_text"))
        .doesNotContain("en.attente@example.test")
        .doesNotContain("marie.profil@example.test");

    long beforeSecond = maxAuditSequence();
    EntityExchangeResult<String> again = deleteEmail(IDENTITY.tokenFor("subject-marie"));
    assertThat(again.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(auditEntriesAfter(beforeSecond)).isEmpty();
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void returnsStableValidationErrorsAndInvalidRequestWithoutWrite() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    long before = maxAuditSequence();
    String token = IDENTITY.tokenFor("subject-marie");

    EntityExchangeResult<String> missing = requestEmail("{}", token);
    assertThat(missing.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(missing).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(fieldErrorCodes(body(missing))).containsExactly(tuple("email", "REQUIRED"));

    EntityExchangeResult<String> tooLong =
        requestEmail("{\"email\":\"" + "a".repeat(321) + "\"}", token);
    assertThat(tooLong.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(fieldErrorCodes(body(tooLong))).containsExactly(tuple("email", "TOO_LONG"));

    EntityExchangeResult<String> invalid = requestEmail("{\"email\":\"pas-un-email\"}", token);
    assertThat(invalid.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(fieldErrorCodes(body(invalid))).containsExactly(tuple("email", "INVALID_EMAIL"));

    EntityExchangeResult<String> language =
        requestEmail("{\"email\":\"valide@example.test\",\"language\":\"de\"}", token);
    assertThat(language.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(fieldErrorCodes(body(language)))
        .containsExactly(tuple("language", "INVALID_LANGUAGE"));

    EntityExchangeResult<String> combined =
        requestEmail("{\"email\":\"\",\"language\":\"de\"}", token);
    assertThat(combined.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(fieldErrorCodes(body(combined)))
        .containsExactly(tuple("email", "REQUIRED"), tuple("language", "INVALID_LANGUAGE"));

    EntityExchangeResult<String> malformed = requestEmail("{", token);
    assertThat(malformed.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformed).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> wrongType = requestEmail("{\"email\":{\"invalide\":true}}", token);
    assertThat(wrongType.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(wrongType).path("code").asString()).isEqualTo("INVALID_REQUEST");

    assertThat(countRows("email_change_requests")).isZero();
    assertThat(countRows("jobs")).isZero();
    assertThat(auditEntriesAfter(before)).isEmpty();
  }

  @Test
  void refusesEmailUsedByAnotherPersonOrTargetedByAnotherPendingRequest() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    Person paul = createPerson("paul.autre@example.test");
    createActiveAccount(paul.id(), "subject-paul", Profile.INTERVENANT);
    long before = maxAuditSequence();

    EntityExchangeResult<String> usedByPerson =
        requestEmail("{\"email\":\"paul.autre@example.test\"}", IDENTITY.tokenFor("subject-marie"));
    assertThat(usedByPerson.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(usedByPerson).path("code").asString()).isEqualTo("PERSON_EMAIL_ALREADY_EXISTS");

    requestEmail("{\"email\":\"cible@example.test\"}", IDENTITY.tokenFor("subject-marie"));
    EntityExchangeResult<String> targetedByPending =
        requestEmail("{\"email\":\"cible@example.test\"}", IDENTITY.tokenFor("subject-paul"));
    assertThat(targetedByPending.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(targetedByPending).path("code").asString())
        .isEqualTo("PERSON_EMAIL_ALREADY_EXISTS");

    assertThat(countRows("email_change_requests")).isEqualTo(1);
    assertThat(
            jdbcTemplate.queryForObject("select person_id from email_change_requests", UUID.class))
        .isEqualTo(marie.id());
    assertThat(countRows("jobs")).isEqualTo(2);
    assertThat(auditEntriesAfter(before))
        .extracting(row -> row.get("event_type"))
        .containsExactly("PERSON_EMAIL_CHANGE_REQUESTED");
  }

  @Test
  void refusesEmailHeldByForeignKeycloakUserAndSurfacesKeycloakOutage() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    identityProvider.createUser(
        new IdentityProviderUser("prise.keycloak@example.test", "Prenom", "Nom"));
    long before = maxAuditSequence();

    EntityExchangeResult<String> conflict =
        requestEmail(
            "{\"email\":\"prise.keycloak@example.test\"}", IDENTITY.tokenFor("subject-marie"));
    assertThat(conflict.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(conflict).path("code").asString()).isEqualTo("PERSON_EMAIL_ALREADY_EXISTS");
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(countRows("jobs")).isZero();
    assertThat(auditEntriesAfter(before)).isEmpty();

    KEYCLOAK.failAdminRequests(503);
    EntityExchangeResult<String> unavailable =
        requestEmail("{\"email\":\"libre@example.test\"}", IDENTITY.tokenFor("subject-marie"));
    assertThat(unavailable.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(body(unavailable).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(countRows("jobs")).isZero();
    assertThat(auditEntriesAfter(before)).isEmpty();
    KEYCLOAK.reset();
  }

  @Test
  void enforcesSelfServiceAccountLifecycleAndAnonymizationRules() {
    Person marie = createPerson("marie.profil@example.test");
    UserAccount account = createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);

    client
        .put()
        .uri("/api/v1/me/email")
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"email\":\"nouvelle@example.test\"}")
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client.delete().uri("/api/v1/me/email").exchange().expectStatus().isUnauthorized();

    EntityExchangeResult<String> missingAccount =
        requestEmail(
            "{\"email\":\"nouvelle@example.test\"}", IDENTITY.tokenFor("subject-sans-compte"));
    assertThat(missingAccount.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(body(missingAccount).path("code").asString()).isEqualTo("ACCOUNT_NOT_FOUND");

    jdbcTemplate.update("update user_accounts set status = 'DISABLED' where id = ?", account.id());
    long beforeDisabled = maxAuditSequence();
    EntityExchangeResult<String> disabled =
        requestEmail("{\"email\":\"nouvelle@example.test\"}", IDENTITY.tokenFor("subject-marie"));
    assertThat(disabled.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(disabled).path("code").asString()).isEqualTo("ACCESS_DENIED");
    assertThat(auditEntriesAfter(beforeDisabled))
        .extracting(row -> row.get("event_type"), row -> row.get("details_reason"))
        .containsExactly(tuple("ACCESS_DENIED", "ACCOUNT_DISABLED"));
    EntityExchangeResult<String> disabledDelete = deleteEmail(IDENTITY.tokenFor("subject-marie"));
    assertThat(disabledDelete.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(disabledDelete).path("code").asString()).isEqualTo("ACCESS_DENIED");
    jdbcTemplate.update("update user_accounts set status = 'ACTIVE' where id = ?", account.id());

    requestEmail("{\"email\":\"en.attente@example.test\"}", IDENTITY.tokenFor("subject-marie"));
    seedAdministrator();
    client
        .post()
        .uri("/api/v1/persons/{id}/anonymize", marie.id())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.validToken())
        .exchange()
        .expectStatus()
        .isOk();

    assertThat(countRows("email_change_requests")).isZero();
    long beforeAnonymized = maxAuditSequence();
    EntityExchangeResult<String> anonymized =
        requestEmail("{\"email\":\"retour@example.test\"}", IDENTITY.tokenFor("subject-marie"));
    assertThat(anonymized.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(anonymized).path("code").asString()).isEqualTo("PERSON_ANONYMIZED");
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(countRows("jobs")).isEqualTo(2);
    assertThat(auditEntriesAfter(beforeAnonymized)).isEmpty();

    JsonNode profile = body(get("/api/v1/me", IDENTITY.tokenFor("subject-marie")));
    assertThat(profile.path("pendingEmail").isNull()).isTrue();
    assertThat(profile.path("pendingEmailExpiresAt").isNull()).isTrue();
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void hidesExpiredRequestAndPurgesItOpportunistically() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    requestEmail("{\"email\":\"expiree@example.test\"}", IDENTITY.tokenFor("subject-marie"));
    jdbcTemplate.update(
        """
        update email_change_requests
        set created_at = created_at - interval '48 hours',
            expires_at = expires_at - interval '48 hours'
        """);
    String token = IDENTITY.tokenFor("subject-marie");

    JsonNode profile = body(get("/api/v1/me", token));
    assertThat(profile.path("pendingEmail").isNull()).isTrue();
    assertThat(profile.path("pendingEmailExpiresAt").isNull()).isTrue();

    long before = maxAuditSequence();
    EntityExchangeResult<String> cancel = deleteEmail(token);
    assertThat(cancel.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(auditEntriesAfter(before)).isEmpty();

    requestEmail("{\"email\":\"expiree2@example.test\"}", token);
    jdbcTemplate.update(
        """
        update email_change_requests
        set created_at = created_at - interval '48 hours',
            expires_at = expires_at - interval '48 hours'
        """);
    requestEmail("{\"email\":\"fraiche@example.test\"}", token);
    assertThat(
            jdbcTemplate.queryForList("select new_email from email_change_requests", String.class))
        .containsExactly("fraiche@example.test");
  }

  @Test
  void auditScreenFiltersNewEmailChangeEventsAndResolvesTargetPerson() {
    Person marie = createPerson("marie.profil@example.test");
    createActiveAccount(marie.id(), "subject-marie", Profile.INTERVENANT);
    seedAdministrator();
    requestEmail("{\"email\":\"nouvelle@example.test\"}", IDENTITY.tokenFor("subject-marie"));
    deleteEmail(IDENTITY.tokenFor("subject-marie"));

    JsonNode requested =
        body(
            get(
                "/api/v1/audit-log?eventType=PERSON_EMAIL_CHANGE_REQUESTED",
                IDENTITY.validToken()));
    assertThat(requested.path("totalElements").asLong()).isEqualTo(1);
    JsonNode item = requested.path("items").get(0);
    assertThat(item.path("eventType").asString()).isEqualTo("PERSON_EMAIL_CHANGE_REQUESTED");
    assertThat(item.path("actor").asString()).isEqualTo("subject-marie");
    assertThat(item.path("actorFirstName").asString()).isEqualTo("Marie");
    assertThat(item.path("actorLastName").asString()).isEqualTo("Dupont");
    assertThat(item.path("personFirstName").asString()).isEqualTo("Marie");
    assertThat(item.path("personLastName").asString()).isEqualTo("Dupont");
    assertThat(item.path("details").path("channel").asString()).isEqualTo("SELF_SERVICE");

    JsonNode cancelled =
        body(
            get(
                "/api/v1/audit-log?eventType=PERSON_EMAIL_CHANGE_CANCELLED",
                IDENTITY.validToken()));
    assertThat(cancelled.path("totalElements").asLong()).isEqualTo(1);
    assertThat(cancelled.path("items").get(0).path("eventType").asString())
        .isEqualTo("PERSON_EMAIL_CHANGE_CANCELLED");
    assertThat(cancelled.path("items").get(0).path("personLastName").asString())
        .isEqualTo("Dupont");
  }

  @Test
  void exposesEmailChangeOperationsInRuntimeOpenApiDocument() {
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
    JsonNode path = document.path("paths").path("/api/v1/me/email");
    JsonNode put = path.path("put");
    JsonNode delete = path.path("delete");
    assertThat(put.path("operationId").asString()).isEqualTo("requestEmailChange");
    assertThat(delete.path("operationId").asString()).isEqualTo("cancelEmailChange");
    assertThat(
            put.path("requestBody")
                .path("content")
                .path("application/json")
                .path("schema")
                .path("$ref")
                .asString())
        .endsWith("UpdateMyEmailRequest");
    for (String status : List.of("202", "204", "400", "401", "403", "404", "409", "503")) {
      assertThat(put.path("responses").has(status)).as("put response %s", status).isTrue();
    }
    for (String status : List.of("204", "401", "403", "404")) {
      assertThat(delete.path("responses").has(status)).as("delete response %s", status).isTrue();
    }
    JsonNode schemas = document.path("components").path("schemas");
    JsonNode requestSchema = schemas.path("UpdateMyEmailRequest");
    assertThat(requestSchema.path("properties").has("email")).isTrue();
    assertThat(requestSchema.path("properties").has("language")).isTrue();
    assertThat(requestSchema.path("properties").path("language").path("enum").toString())
        .contains("\"fr\"", "\"ar\"", "\"en\"");
    assertThat(requestSchema.path("required").toString()).contains("\"email\"");
    JsonNode pendingSchema = schemas.path("PendingEmailChangeResponse");
    assertThat(pendingSchema.path("properties").has("pendingEmail")).isTrue();
    assertThat(pendingSchema.path("properties").has("pendingEmailExpiresAt")).isTrue();
    JsonNode profileSchema = schemas.path("MyProfileResponse");
    assertThat(profileSchema.path("properties").has("pendingEmail")).isTrue();
    assertThat(profileSchema.path("properties").has("pendingEmailExpiresAt")).isTrue();
    assertThat(profileSchema.path("required").toString())
        .contains("\"pendingEmail\"", "\"pendingEmailExpiresAt\"");
    assertThat(schemas.path("FieldError").path("properties").path("code").path("enum").toString())
        .contains("INVALID_LANGUAGE");
  }

  private void seedAdministrator() {
    Person admin = createPerson("administrateur@example.test");
    createActiveAccount(admin.id(), ADMIN_SUBJECT, Profile.ADMINISTRATEUR);
  }

  private Person createPerson(String email) {
    return personRepository.save(Person.create("Dupont", "Marie", BIRTH_DATE, email, null));
  }

  private UserAccount createActiveAccount(UUID personId, String subject, Profile profile) {
    return userAccountRepository.save(
        UserAccount.create(personId, subject, Set.of(profile)).acceptInvitation());
  }

  private EntityExchangeResult<String> requestEmail(String body, String token) {
    return client
        .put()
        .uri("/api/v1/me/email")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectBody(String.class)
        .returnResult();
  }

  private EntityExchangeResult<String> deleteEmail(String token) {
    return client
        .delete()
        .uri("/api/v1/me/email")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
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
               details->>'channel' as details_channel,
               details->>'reason' as details_reason,
               details::text as details_text
        from audit_logs
        where sequence > ?
        order by sequence
        """,
        sequence);
  }

  private long countRows(String table) {
    Long count = jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
    return count == null ? 0L : count;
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
