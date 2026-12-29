package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import fr.unify.identity.application.EmailChangeRequestRepository;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.EmailChangeToken;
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
class PersonEmailChangeAdministrationIntegrationTest extends SharedIntegrationTest {

  private static final String PSEUDONYM_KEY = SharedTestInfrastructure.PSEUDONYM_KEY;
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final KeycloakAdminStub KEYCLOAK = SharedTestInfrastructure.KEYCLOAK;
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final String ADMIN_SUBJECT = "unify-user";

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PersonRepository personRepository;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private EmailChangeRequestRepository emailChangeRequests;
  @Autowired private IdentityProviderPort identityProvider;
  @Autowired private VerifyAuditChainUseCase verifyAuditChainUseCase;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    SharedTestInfrastructure.resetState();
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    seedAdministrator();
  }

  @Test
  void administratorRequestsDeferredEmailChangeForAccountAndExposesPendingState() {
    Person target = createPerson("marie.ancienne@example.test");
    UserAccount account = createAccount(target.id(), Profile.INTERVENANT);
    String targetToken = IDENTITY.tokenFor(account.subject());
    long beforeAudit = maxAuditSequence();
    Instant before = Instant.now();

    EntityExchangeResult<String> response =
        putPersonEmail(
            target.id(),
            """
            {"email":"  Nouvelle.Adresse@Example.TEST ","language":"ar"}
            """,
            IDENTITY.validToken());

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
            select id, person_id, new_email, language, requested_by, channel, token_hash
            from email_change_requests where person_id = ?
            """,
            target.id());
    assertThat(stored.get("new_email")).isEqualTo("nouvelle.adresse@example.test");
    assertThat(stored.get("language")).isEqualTo("ar");
    assertThat(stored.get("requested_by")).isEqualTo(ADMIN_SUBJECT);
    assertThat(stored.get("channel")).isEqualTo("ADMINISTRATION");
    assertThat(stored.get("token_hash")).isNull();
    UUID requestId = (UUID) stored.get("id");

    assertThat(personRepository.findById(target.id()).orElseThrow().email())
        .isEqualTo("marie.ancienne@example.test");
    assertThat(KEYCLOAK.emailOf(account.subject())).isEqualTo("marie.ancienne@example.test");
    assertThat(KEYCLOAK.usernameOf(account.subject())).isEqualTo("marie.ancienne@example.test");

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
          .doesNotContain("marie.ancienne@example.test")
          .doesNotContain("token");
    }

    List<Map<String, Object>> audits = auditEntriesAfter(beforeAudit);
    assertThat(audits).hasSize(1);
    Map<String, Object> audit = audits.get(0);
    assertThat(audit.get("event_type")).isEqualTo("PERSON_EMAIL_CHANGE_REQUESTED");
    assertThat(audit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.get("person_pseudonym")).isEqualTo(expectedPseudonym(target.id()));
    assertThat(audit.get("details_channel")).isEqualTo("ADMINISTRATION");
    assertThat((String) audit.get("details_text"))
        .doesNotContain("nouvelle.adresse@example.test")
        .doesNotContain("marie.ancienne@example.test");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();

    JsonNode detail = body(get("/api/v1/persons/" + target.id(), IDENTITY.validToken()));
    assertThat(detail.path("email").asString()).isEqualTo("marie.ancienne@example.test");
    assertThat(detail.path("pendingEmail").asString()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(detail.path("pendingEmailExpiresAt").asString()).isEqualTo(expiresAt.toString());

    JsonNode profile = body(get("/api/v1/me", targetToken));
    assertThat(profile.path("pendingEmail").asString()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(profile.path("pendingEmailExpiresAt").asString()).isEqualTo(expiresAt.toString());

    JsonNode auditPage =
        body(
            get(
                "/api/v1/audit-log?eventType=PERSON_EMAIL_CHANGE_REQUESTED",
                IDENTITY.validToken()));
    assertThat(auditPage.path("totalElements").asLong()).isEqualTo(1);
    JsonNode auditItem = auditPage.path("items").get(0);
    assertThat(auditItem.path("actor").asString()).isEqualTo(ADMIN_SUBJECT);
    assertThat(auditItem.path("personFirstName").asString()).isEqualTo("Marie");
    assertThat(auditItem.path("personLastName").asString()).isEqualTo("Dupont");
    assertThat(auditItem.path("details").path("channel").asString()).isEqualTo("ADMINISTRATION");
  }

  @Test
  void administratorRequestsEnglishEmailChangeWithMinimalOutboxJobs() {
    Person target = createPerson("marie.ancienne@example.test");
    UserAccount account = createAccount(target.id(), Profile.INTERVENANT);
    long beforeAudit = maxAuditSequence();

    EntityExchangeResult<String> response =
        putPersonEmail(
            target.id(),
            """
            {"email":"nouvelle.en@example.test","language":"en"}
            """,
            IDENTITY.validToken());

    assertThat(response.getStatus()).isEqualTo(HttpStatus.ACCEPTED);
    Map<String, Object> stored =
        jdbcTemplate.queryForMap(
            """
            select id, language, channel, requested_by
            from email_change_requests where person_id = ?
            """,
            target.id());
    assertThat(stored.get("language")).isEqualTo("en");
    assertThat(stored.get("channel")).isEqualTo("ADMINISTRATION");
    assertThat(stored.get("requested_by")).isEqualTo(ADMIN_SUBJECT);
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
          .doesNotContain("marie.ancienne@example.test");
    }
    assertThat(KEYCLOAK.emailOf(account.subject())).isEqualTo("marie.ancienne@example.test");
    assertThat(auditEntriesAfter(beforeAudit))
        .extracting(row -> row.get("event_type"), row -> row.get("details_channel"))
        .containsExactly(tuple("PERSON_EMAIL_CHANGE_REQUESTED", "ADMINISTRATION"));
  }

  @Test
  void administratorDeferredRequestIsNoOpForCurrentAddressAndReplacesPendingRequestWhenResent() {
    Person target = createPerson("marie.ancienne@example.test");
    createAccount(target.id(), Profile.INTERVENANT);
    long beforeAudit = maxAuditSequence();

    EntityExchangeResult<String> first =
        putPersonEmail(
            target.id(),
            """
            {"email":"premiere@example.test","language":"fr"}
            """,
            IDENTITY.validToken());
    UUID firstId = requestIdFor(target.id());
    assertThat(first.getStatus()).isEqualTo(HttpStatus.ACCEPTED);

    long auditAfterFirst = maxAuditSequence();
    EntityExchangeResult<String> sameAsCurrent =
        putPersonEmail(
            target.id(),
            """
            {"email":" MARIE.ANCIENNE@Example.TEST "}
            """,
            IDENTITY.validToken());
    assertThat(sameAsCurrent.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(requestIdFor(target.id())).isEqualTo(firstId);
    assertThat(auditEntriesAfter(auditAfterFirst)).isEmpty();

    EntityExchangeResult<String> sameTarget =
        putPersonEmail(
            target.id(),
            """
            {"email":"premiere@example.test","language":"ar"}
            """,
            IDENTITY.validToken());
    UUID secondId = requestIdFor(target.id());
    assertThat(sameTarget.getStatus()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(secondId).isNotEqualTo(firstId);
    assertThat(countRows("email_change_requests")).isEqualTo(1);
    assertThat(countRows("jobs")).isEqualTo(4);
    assertThat(auditEntriesAfter(beforeAudit))
        .extracting(row -> row.get("event_type"))
        .containsExactly("PERSON_EMAIL_CHANGE_REQUESTED");

    long auditBeforeTargetChange = maxAuditSequence();
    EntityExchangeResult<String> changedTarget =
        putPersonEmail(
            target.id(),
            """
            {"email":"seconde@example.test"}
            """,
            IDENTITY.validToken());
    assertThat(changedTarget.getStatus()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(auditEntriesAfter(auditBeforeTargetChange))
        .extracting(row -> row.get("event_type"), row -> row.get("details_channel"))
        .containsExactly(tuple("PERSON_EMAIL_CHANGE_REQUESTED", "ADMINISTRATION"));
    assertThat(body(changedTarget).path("pendingEmail").asString())
        .isEqualTo("seconde@example.test");
  }

  @Test
  void administratorCancelsPendingEmailChangeIdempotentlyWithAudit() {
    Person target = createPerson("marie.ancienne@example.test");
    createAccount(target.id(), Profile.INTERVENANT);
    putPersonEmail(
        target.id(),
        """
        {"email":"nouvelle@example.test"}
        """,
        IDENTITY.validToken());
    long beforeAudit = maxAuditSequence();

    EntityExchangeResult<String> cancelled = deletePersonEmail(target.id(), IDENTITY.validToken());

    assertThat(cancelled.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(countRows("email_change_requests")).isZero();
    List<Map<String, Object>> audits = auditEntriesAfter(beforeAudit);
    assertThat(audits).hasSize(1);
    Map<String, Object> audit = audits.get(0);
    assertThat(audit.get("event_type")).isEqualTo("PERSON_EMAIL_CHANGE_CANCELLED");
    assertThat(audit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.get("person_pseudonym")).isEqualTo(expectedPseudonym(target.id()));
    assertThat(audit.get("details_channel")).isEqualTo("ADMINISTRATION");
    assertThat((String) audit.get("details_text"))
        .doesNotContain("nouvelle@example.test")
        .doesNotContain("marie.ancienne@example.test");

    long auditAfterCancel = maxAuditSequence();
    EntityExchangeResult<String> cancelledAgain =
        deletePersonEmail(target.id(), IDENTITY.validToken());
    assertThat(cancelledAgain.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(auditEntriesAfter(auditAfterCancel)).isEmpty();

    Person withoutAccount = createPerson("sans.compte@example.test");
    long auditBeforeNoop = maxAuditSequence();
    EntityExchangeResult<String> noop =
        deletePersonEmail(withoutAccount.id(), IDENTITY.validToken());
    assertThat(noop.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(auditEntriesAfter(auditBeforeNoop)).isEmpty();
  }

  @Test
  void confirmationOfAdministrativeRequestKeepsDisabledAccountDisabledAndAttributesAdminActor() {
    Person target = createPerson("marie.desactivee@example.test");
    UserAccount account = createAccount(target.id(), Profile.INTERVENANT).disable();
    userAccountRepository.save(account);
    identityProvider.disableUser(account.subject());
    String token = "jeton-admin-desactive-0123456789";

    EntityExchangeResult<String> request =
        putPersonEmail(
            target.id(),
            """
            {"email":"nouvelle.desactivee@example.test"}
            """,
            IDENTITY.validToken());
    assertThat(request.getStatus()).isEqualTo(HttpStatus.ACCEPTED);
    UUID requestId = requestIdFor(target.id());
    storeTokenHash(requestId, token);
    long beforeAudit = maxAuditSequence();
    int activationsBefore = KEYCLOAK.activationRequestCount();

    EntityExchangeResult<String> confirmation = confirm(token);

    assertThat(confirmation.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(personRepository.findById(target.id()).orElseThrow().email())
        .isEqualTo("nouvelle.desactivee@example.test");
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(KEYCLOAK.emailOf(account.subject())).isEqualTo("nouvelle.desactivee@example.test");
    assertThat(KEYCLOAK.usernameOf(account.subject()))
        .isEqualTo("nouvelle.desactivee@example.test");
    assertThat(KEYCLOAK.emailVerifiedOf(account.subject())).isTrue();
    assertThat(KEYCLOAK.isEnabled(account.subject())).isFalse();
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(activationsBefore);
    assertThat(
            jdbcTemplate.queryForObject(
                "select status from user_accounts where id = ?", String.class, account.id()))
        .isEqualTo("DISABLED");
    assertThat(KEYCLOAK.logoutSubjects()).contains(account.subject());

    List<Map<String, Object>> audits = auditEntriesAfter(beforeAudit);
    assertThat(audits).hasSize(1);
    assertThat(audits.get(0).get("event_type")).isEqualTo("PERSON_UPDATED");
    assertThat(audits.get(0).get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat(audits.get(0).get("details_fields")).isEqualTo("email");
    assertThat((String) audits.get(0).get("details_text"))
        .doesNotContain("marie.desactivee@example.test")
        .doesNotContain("nouvelle.desactivee@example.test");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void confirmationOfAdministrativeRequestResendsActivationForPendingInvitation() {
    Person target = createPerson("marie.invitee@example.test");
    UserAccount account = createAccount(target.id(), Profile.INTERVENANT, false);
    String token = "jeton-admin-invitation-0123456789";

    assertThat(
            putPersonEmail(
                    target.id(),
                    """
                    {"email":"nouvelle.invitee@example.test"}
                    """,
                    IDENTITY.validToken())
                .getStatus())
        .isEqualTo(HttpStatus.ACCEPTED);
    storeTokenHash(requestIdFor(target.id()), token);
    int activationsBefore = KEYCLOAK.activationRequestCount();

    assertThat(confirm(token).getStatus()).isEqualTo(HttpStatus.NO_CONTENT);

    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(activationsBefore + 1);
    assertThat(KEYCLOAK.activationSubjects()).contains(account.subject());
    assertThat(personRepository.findById(target.id()).orElseThrow().email())
        .isEqualTo("nouvelle.invitee@example.test");
  }

  @Test
  void validatesAdministrativeRequestAndReturnsStableCodesWithoutWrites() {
    Person target = createPerson("marie.ancienne@example.test");
    createAccount(target.id(), Profile.INTERVENANT);
    long beforeAudit = maxAuditSequence();

    assertValidation(
        putPersonEmail(target.id(), "{}", IDENTITY.validToken()), tuple("email", "REQUIRED"));
    assertValidation(
        putPersonEmail(
            target.id(),
            """
            {"email":"%s"}
            """
                .formatted("a".repeat(321)),
            IDENTITY.validToken()),
        tuple("email", "TOO_LONG"));
    assertValidation(
        putPersonEmail(
            target.id(),
            """
            {"email":"pas-un-email"}
            """,
            IDENTITY.validToken()),
        tuple("email", "INVALID_EMAIL"));
    assertValidation(
        putPersonEmail(
            target.id(),
            """
            {"email":"valide@example.test","language":"de"}
            """,
            IDENTITY.validToken()),
        tuple("language", "INVALID_LANGUAGE"));
    assertValidation(
        putPersonEmail(
            target.id(),
            """
            {"email":"","language":"de"}
            """,
            IDENTITY.validToken()),
        tuple("email", "REQUIRED"),
        tuple("language", "INVALID_LANGUAGE"));

    EntityExchangeResult<String> malformed =
        putPersonEmail(target.id(), "{", IDENTITY.validToken());
    assertThat(malformed.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformed).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> malformedId =
        put(
            "/api/v1/persons/pas-un-uuid/email",
            """
            {"email":"valide@example.test"}
            """,
            IDENTITY.validToken());
    assertThat(malformedId.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformedId).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> malformedDelete =
        delete("/api/v1/persons/pas-un-uuid/email", IDENTITY.validToken());
    assertThat(malformedDelete.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(malformedDelete).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> unknown =
        putPersonEmail(
            UUID.randomUUID(),
            """
            {"email":"valide@example.test"}
            """,
            IDENTITY.validToken());
    assertThat(unknown.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(body(unknown).path("code").asString()).isEqualTo("PERSON_NOT_FOUND");

    EntityExchangeResult<String> anonymizedTarget =
        client
            .post()
            .uri("/api/v1/persons/{id}/anonymize", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.validToken())
            .exchange()
            .expectBody(String.class)
            .returnResult();
    assertThat(anonymizedTarget.getStatus()).isEqualTo(HttpStatus.OK);
    EntityExchangeResult<String> anonymized =
        putPersonEmail(
            target.id(),
            """
            {"email":"valide@example.test"}
            """,
            IDENTITY.validToken());
    assertThat(anonymized.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(anonymized).path("code").asString()).isEqualTo("PERSON_ANONYMIZED");

    assertThat(countRows("email_change_requests")).isZero();
    assertThat(countRows("jobs")).isZero();
    assertThat(auditEntriesAfter(beforeAudit))
        .extracting(row -> row.get("event_type"))
        .containsExactly("PERSON_ANONYMIZED");
  }

  @Test
  void enforcesPermissionAccountLifecycleAndIsolationOnAdministrativeEmailEndpoints() {
    Person target = createPerson("marie.cible@example.test");
    createAccount(target.id(), Profile.INTERVENANT);
    Person other = createPerson("paul.auteur@example.test");
    UserAccount otherAccount = createAccount(other.id(), Profile.INTERVENANT);
    String otherToken = IDENTITY.tokenFor(otherAccount.subject());

    EntityExchangeResult<String> forbiddenPut =
        putPersonEmail(
            target.id(),
            """
            {"email":"nouvelle@example.test"}
            """,
            otherToken);
    assertThat(forbiddenPut.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(forbiddenPut).path("code").asString()).isEqualTo("ACCESS_DENIED");
    EntityExchangeResult<String> forbiddenDelete = deletePersonEmail(target.id(), otherToken);
    assertThat(forbiddenDelete.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(forbiddenDelete).path("code").asString()).isEqualTo("ACCESS_DENIED");

    EntityExchangeResult<String> grant =
        client
            .post()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.validToken())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"module":"person","feature":"person","action":"UPDATE"}
                """)
            .exchange()
            .expectBody(String.class)
            .returnResult();
    assertThat(grant.getStatus()).isEqualTo(HttpStatus.CREATED);

    EntityExchangeResult<String> allowed =
        putPersonEmail(
            target.id(),
            """
            {"email":"nouvelle@example.test"}
            """,
            otherToken);
    assertThat(allowed.getStatus()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(requestIdFor(target.id())).isNotNull();
    assertThat(countRows("email_change_requests")).isEqualTo(1);

    client
        .delete()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/UPDATE")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.validToken())
        .exchange()
        .expectStatus()
        .isOk();
    EntityExchangeResult<String> deniedAfterRevoke =
        putPersonEmail(
            target.id(),
            """
            {"email":"seconde@example.test"}
            """,
            otherToken);
    assertThat(deniedAfterRevoke.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);

    jdbcTemplate.update(
        "update user_accounts set status = 'DISABLED' where subject = ?", ADMIN_SUBJECT);
    EntityExchangeResult<String> disabledAdmin =
        putPersonEmail(
            target.id(),
            """
            {"email":"seconde@example.test"}
            """,
            IDENTITY.validToken());
    assertThat(disabledAdmin.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(disabledAdmin).path("code").asString()).isEqualTo("ACCESS_DENIED");

    jdbcTemplate.update(
        "update user_accounts set status = 'ACTIVE' where subject = ?", ADMIN_SUBJECT);
    EntityExchangeResult<String> unknownAccount =
        putPersonEmail(
            target.id(),
            """
            {"email":"seconde@example.test"}
            """,
            IDENTITY.tokenFor("subject-sans-compte"));
    assertThat(unknownAccount.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(unknownAccount).path("code").asString()).isEqualTo("ACCESS_DENIED");

    client
        .put()
        .uri("/api/v1/persons/{id}/email", target.id())
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"email":"seconde@example.test"}
            """)
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client
        .delete()
        .uri("/api/v1/persons/{id}/email", target.id())
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void refusesEmailUsedByAnotherPersonPendingRequestKeycloakUserOrProviderOutage() {
    Person target = createPerson("marie.cible@example.test");
    createAccount(target.id(), Profile.INTERVENANT);
    long beforeAudit = maxAuditSequence();

    Person occupied = createPerson("occupee@example.test");
    assertConflict(
        putPersonEmail(
            target.id(),
            """
            {"email":"occupee@example.test"}
            """,
            IDENTITY.validToken()));
    Person other = createPerson("paul.autre@example.test");
    emailChangeRequests.save(
        EmailChangeRequest.create(
            other.id(),
            "ciblee@example.test",
            null,
            "subject-paul",
            EmailChangeChannel.SELF_SERVICE,
            Instant.now()));
    assertConflict(
        putPersonEmail(
            target.id(),
            """
            {"email":"ciblee@example.test"}
            """,
            IDENTITY.validToken()));
    identityProvider.createUser(
        new IdentityProviderUser("keycloak.prise@example.test", "Paul", "Autre"));
    assertConflict(
        putPersonEmail(
            target.id(),
            """
            {"email":"keycloak.prise@example.test"}
            """,
            IDENTITY.validToken()));

    KEYCLOAK.failAdminRequests(500);
    EntityExchangeResult<String> unavailable =
        putPersonEmail(
            target.id(),
            """
            {"email":"indisponible@example.test"}
            """,
            IDENTITY.validToken());
    assertThat(unavailable.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(body(unavailable).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    KEYCLOAK.failAdminRequests(0);

    assertThat(personRepository.findById(occupied.id()).orElseThrow().email())
        .isEqualTo("occupee@example.test");
    assertThat(personRepository.findById(target.id()).orElseThrow().email())
        .isEqualTo("marie.cible@example.test");
    assertThat(countRows("email_change_requests")).isEqualTo(1);
    assertThat(auditEntriesAfter(beforeAudit))
        .noneMatch(row -> "PERSON_EMAIL_CHANGE_REQUESTED".equals(row.get("event_type")));
  }

  @Test
  void updatesEmailDirectlyForPersonWithoutAccountAuditsAndCreatesNoRequestOrJob() {
    Person target = createPerson("marie.directe@example.test");
    long beforeAudit = maxAuditSequence();

    EntityExchangeResult<String> response =
        putPersonEmail(
            target.id(),
            """
            {"email":"  Nouvelle.Directe@Example.TEST ","language":"ar"}
            """,
            IDENTITY.validToken());

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    JsonNode body = body(response);
    assertThat(body.path("id").asString()).isEqualTo(target.id().toString());
    assertThat(body.path("lastName").asString()).isEqualTo("Dupont");
    assertThat(body.path("firstName").asString()).isEqualTo("Marie");
    assertThat(body.path("birthDate").asString()).isEqualTo("1990-05-12");
    assertThat(body.path("email").asString()).isEqualTo("nouvelle.directe@example.test");
    assertThat(body.path("pendingEmail").isNull()).isTrue();
    assertThat(body.path("pendingEmailExpiresAt").isNull()).isTrue();

    assertThat(personRepository.findById(target.id()).orElseThrow().email())
        .isEqualTo("nouvelle.directe@example.test");
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(countRows("jobs")).isZero();
    List<Map<String, Object>> audits = auditEntriesAfter(beforeAudit);
    assertThat(audits).hasSize(1);
    Map<String, Object> audit = audits.get(0);
    assertThat(audit.get("event_type")).isEqualTo("PERSON_UPDATED");
    assertThat(audit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.get("person_pseudonym")).isEqualTo(expectedPseudonym(target.id()));
    assertThat(audit.get("details_fields")).isEqualTo("email");
    assertThat((String) audit.get("details_text"))
        .doesNotContain("nouvelle.directe@example.test")
        .doesNotContain("marie.directe@example.test");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();

    JsonNode detail = body(get("/api/v1/persons/" + target.id(), IDENTITY.validToken()));
    assertThat(detail.path("email").asString()).isEqualTo("nouvelle.directe@example.test");
    assertThat(detail.path("pendingEmail").isNull()).isTrue();
    assertThat(detail.path("pendingEmailExpiresAt").isNull()).isTrue();

    long auditBeforeSame = maxAuditSequence();
    EntityExchangeResult<String> same =
        putPersonEmail(
            target.id(),
            """
            {"email":" NOUVELLE.DIRECTE@Example.TEST "}
            """,
            IDENTITY.validToken());
    assertThat(same.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(body(same).path("email").asString()).isEqualTo("nouvelle.directe@example.test");
    assertThat(auditEntriesAfter(auditBeforeSame)).isEmpty();
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(countRows("jobs")).isZero();

    long auditBeforeDelete = maxAuditSequence();
    assertThat(deletePersonEmail(target.id(), IDENTITY.validToken()).getStatus())
        .isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(auditEntriesAfter(auditBeforeDelete)).isEmpty();
  }

  @Test
  void refusesDirectEmailUpdateForConflictsAnonymizationValidationAndProviderOutage() {
    Person target = createPerson("marie.directe@example.test");
    long beforeAudit = maxAuditSequence();

    Person occupied = createPerson("occupee@example.test");
    assertConflict(
        putPersonEmail(
            target.id(),
            """
            {"email":"occupee@example.test"}
            """,
            IDENTITY.validToken()));
    Person other = createPerson("paul.autre@example.test");
    emailChangeRequests.save(
        EmailChangeRequest.create(
            other.id(),
            "ciblee@example.test",
            null,
            "subject-paul",
            EmailChangeChannel.SELF_SERVICE,
            Instant.now()));
    assertConflict(
        putPersonEmail(
            target.id(),
            """
            {"email":"ciblee@example.test"}
            """,
            IDENTITY.validToken()));
    identityProvider.createUser(
        new IdentityProviderUser("keycloak.prise@example.test", "Paul", "Autre"));
    assertConflict(
        putPersonEmail(
            target.id(),
            """
            {"email":"keycloak.prise@example.test"}
            """,
            IDENTITY.validToken()));

    assertValidation(
        putPersonEmail(
            target.id(),
            """
            {"email":"pas-un-email","language":"de"}
            """,
            IDENTITY.validToken()),
        tuple("email", "INVALID_EMAIL"),
        tuple("language", "INVALID_LANGUAGE"));

    KEYCLOAK.failAdminRequests(500);
    EntityExchangeResult<String> unavailable =
        putPersonEmail(
            target.id(),
            """
            {"email":"indisponible@example.test"}
            """,
            IDENTITY.validToken());
    assertThat(unavailable.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(body(unavailable).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    KEYCLOAK.failAdminRequests(0);

    assertThat(personRepository.findById(target.id()).orElseThrow().email())
        .isEqualTo("marie.directe@example.test");
    assertThat(personRepository.findById(occupied.id()).orElseThrow().email())
        .isEqualTo("occupee@example.test");
    assertThat(auditEntriesAfter(beforeAudit))
        .noneMatch(row -> "PERSON_UPDATED".equals(row.get("event_type")));

    Person anonymized =
        personRepository.save(
            Person.create("Anonyme", "Cible", BIRTH_DATE, "anonyme.cible@example.test", null)
                .anonymize());
    EntityExchangeResult<String> anonymizedResponse =
        putPersonEmail(
            anonymized.id(),
            """
            {"email":"valide@example.test"}
            """,
            IDENTITY.validToken());
    assertThat(anonymizedResponse.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(anonymizedResponse).path("code").asString()).isEqualTo("PERSON_ANONYMIZED");
  }

  @Test
  void exposesAdministrativeEmailOperationsAndPendingFieldsInRuntimeOpenApiDocument() {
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
    JsonNode emailPath = document.path("paths").path("/api/v1/persons/{id}/email");
    JsonNode put = emailPath.path("put");
    JsonNode delete = emailPath.path("delete");
    assertThat(put.path("operationId").asString()).isEqualTo("requestPersonEmailChange");
    assertThat(delete.path("operationId").asString()).isEqualTo("cancelPersonEmailChange");
    assertThat(
            put.path("requestBody")
                .path("content")
                .path("application/json")
                .path("schema")
                .path("$ref")
                .asString())
        .endsWith("UpdatePersonEmailRequest");
    for (String status : List.of("200", "202", "204", "400", "401", "403", "404", "409", "503")) {
      assertThat(put.path("responses").has(status)).as("put response %s", status).isTrue();
    }
    for (String status : List.of("204", "400", "401", "403", "404")) {
      assertThat(delete.path("responses").has(status)).as("delete response %s", status).isTrue();
    }
    assertThat(
            document
                .path("paths")
                .path("/api/v1/persons/{id}")
                .path("get")
                .path("responses")
                .path("200")
                .path("content")
                .path("*/*")
                .path("schema")
                .path("$ref")
                .asString())
        .endsWith("PersonResponse");
    assertThat(
            put.path("responses")
                .path("200")
                .path("content")
                .path("*/*")
                .path("schema")
                .path("$ref")
                .asString())
        .endsWith("PersonResponse");
    assertThat(
            put.path("responses")
                .path("202")
                .path("content")
                .path("*/*")
                .path("schema")
                .path("$ref")
                .asString())
        .endsWith("PendingEmailChangeResponse");
    JsonNode schemas = document.path("components").path("schemas");
    JsonNode requestSchema = schemas.path("UpdatePersonEmailRequest");
    assertThat(requestSchema.path("properties").has("email")).isTrue();
    assertThat(requestSchema.path("properties").has("language")).isTrue();
    assertThat(requestSchema.path("properties").path("language").path("enum").toString())
        .contains("\"fr\"", "\"ar\"", "\"en\"");
    assertThat(requestSchema.path("required").toString()).contains("\"email\"");
    JsonNode personSchema = schemas.path("PersonResponse");
    assertThat(personSchema.path("properties").has("pendingEmail")).isTrue();
    assertThat(personSchema.path("properties").has("pendingEmailExpiresAt")).isTrue();
    assertThat(personSchema.path("required").toString())
        .contains("\"pendingEmail\"", "\"pendingEmailExpiresAt\"");
    JsonNode pendingSchema = schemas.path("PendingEmailChangeResponse");
    assertThat(pendingSchema.path("properties").has("pendingEmail")).isTrue();
    assertThat(pendingSchema.path("properties").has("pendingEmailExpiresAt")).isTrue();
  }

  private void seedAdministrator() {
    Person admin = createPerson("administrateur@example.test");
    userAccountRepository.save(
        UserAccount.create(admin.id(), ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR))
            .acceptInvitation());
  }

  private Person createPerson(String email) {
    return personRepository.save(Person.create("Dupont", "Marie", BIRTH_DATE, email, null));
  }

  private UserAccount createAccount(UUID personId, Profile profile) {
    return createAccount(personId, profile, true);
  }

  private UserAccount createAccount(UUID personId, Profile profile, boolean accepted) {
    Person person = personRepository.findById(personId).orElseThrow();
    String subject =
        identityProvider.createUser(
            new IdentityProviderUser(person.email(), person.firstName(), person.lastName()));
    UserAccount account = UserAccount.create(personId, subject, Set.of(profile));
    if (accepted) {
      account = account.acceptInvitation();
    }
    return userAccountRepository.save(account);
  }

  private UUID requestIdFor(UUID personId) {
    return jdbcTemplate.queryForObject(
        "select id from email_change_requests where person_id = ?", UUID.class, personId);
  }

  private void storeTokenHash(UUID requestId, String token) {
    jdbcTemplate.update(
        "update email_change_requests set token_hash = ? where id = ?",
        EmailChangeToken.hash(token),
        requestId);
  }

  private EntityExchangeResult<String> putPersonEmail(UUID personId, String body, String token) {
    return put("/api/v1/persons/" + personId + "/email", body, token);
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

  private EntityExchangeResult<String> deletePersonEmail(UUID personId, String token) {
    return delete("/api/v1/persons/" + personId + "/email", token);
  }

  private EntityExchangeResult<String> delete(String uri, String token) {
    return client
        .delete()
        .uri(uri)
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

  private EntityExchangeResult<String> confirm(String token) {
    return client
        .post()
        .uri("/api/v1/email-changes/confirm")
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"token\":\"" + token + "\"}")
        .exchange()
        .expectBody(String.class)
        .returnResult();
  }

  private void assertConflict(EntityExchangeResult<String> response) {
    assertThat(response.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_EMAIL_ALREADY_EXISTS");
  }

  private void assertValidation(EntityExchangeResult<String> response, Object... expectedErrors) {
    assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    JsonNode error = body(response);
    assertThat(error.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    List<Object> actual = new ArrayList<>();
    for (JsonNode detail : error.path("details")) {
      actual.add(tuple(detail.path("field").asString(), detail.path("code").asString()));
    }
    assertThat(actual).containsExactlyInAnyOrder(expectedErrors);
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
               details->>'channel' as details_channel,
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
