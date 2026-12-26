package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import fr.unify.identity.application.EmailChangeRequestRepository;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeLanguage;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class EmailChangeConfirmationIntegrationTest extends SharedIntegrationTest {

  private static final String PSEUDONYM_KEY = SharedTestInfrastructure.PSEUDONYM_KEY;
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final KeycloakAdminStub KEYCLOAK = SharedTestInfrastructure.KEYCLOAK;
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final String OLD_EMAIL = "marie.ancienne@example.test";
  private static final String NEW_EMAIL = "marie.nouvelle@example.test";
  private static final String TOKEN = "jeton-confirmation-public-0123456789";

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
    jdbcTemplate.update("delete from user_account_profiles");
    jdbcTemplate.update("delete from user_accounts");
    jdbcTemplate.update("delete from email_change_requests");
    jdbcTemplate.update("delete from session_revocations");
    jdbcTemplate.update("delete from persons");
    KEYCLOAK.reset();
  }

  @Test
  void confirmsAndSwitchesLoginIdentityRevokesSessionsResendActivationAndAuditsChain() {
    SeededPerson target = seedPersonWithAccount(OLD_EMAIL, Profile.INTERVENANT, false, false);
    String previousToken = IDENTITY.tokenFor(target.subject());
    seedRequest(target.person().id(), NEW_EMAIL, target.subject(), TOKEN, expiryFromNow());
    long beforeAudit = maxAuditSequence();
    int activationsBefore = KEYCLOAK.activationRequestCount();

    EntityExchangeResult<String> response = confirm(TOKEN);

    assertThat(response.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(response.getResponseBody()).isNullOrEmpty();

    assertThat(
            jdbcTemplate.queryForObject(
                "select email from persons where id = ?", String.class, target.person().id()))
        .isEqualTo(NEW_EMAIL);
    assertThat(countRows("email_change_requests")).isZero();

    List<Map<String, Object>> audits = auditEntriesAfter(beforeAudit);
    assertThat(audits).hasSize(1);
    Map<String, Object> audit = audits.get(0);
    assertThat(audit.get("event_type")).isEqualTo("PERSON_UPDATED");
    assertThat(audit.get("actor")).isEqualTo(target.subject());
    assertThat(audit.get("person_pseudonym")).isEqualTo(expectedPseudonym(target.person().id()));
    assertThat(audit.get("details_fields")).isEqualTo("email");
    assertThat((String) audit.get("details_text"))
        .doesNotContain(OLD_EMAIL)
        .doesNotContain(NEW_EMAIL);
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();

    assertThat(KEYCLOAK.emailOf(target.subject())).isEqualTo(NEW_EMAIL);
    assertThat(KEYCLOAK.usernameOf(target.subject())).isEqualTo(NEW_EMAIL);
    assertThat(KEYCLOAK.emailVerifiedOf(target.subject())).isTrue();
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(activationsBefore + 1);
    assertThat(KEYCLOAK.logoutSubjects()).contains(target.subject());
    assertThat(countSessionRevocations(target.subject())).isEqualTo(1);

    client
        .get()
        .uri("/api/v1/me")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + previousToken)
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void confirmsAcceptedAndDisabledAccountWithoutActivationResendOrReactivation() {
    SeededPerson target = seedPersonWithAccount(OLD_EMAIL, Profile.INTERVENANT, true, true);
    identityProvider.disableUser(target.subject());
    seedRequest(target.person().id(), NEW_EMAIL, target.subject(), TOKEN, expiryFromNow());
    long beforeAudit = maxAuditSequence();
    int activationsBefore = KEYCLOAK.activationRequestCount();
    int logoutsBefore = KEYCLOAK.logoutSubjects().size();

    EntityExchangeResult<String> response = confirm(TOKEN);

    assertThat(response.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(activationsBefore);
    assertThat(KEYCLOAK.logoutSubjects()).hasSize(logoutsBefore + 1);
    assertThat(KEYCLOAK.emailOf(target.subject())).isEqualTo(NEW_EMAIL);
    assertThat(KEYCLOAK.usernameOf(target.subject())).isEqualTo(NEW_EMAIL);
    assertThat(KEYCLOAK.emailVerifiedOf(target.subject())).isTrue();
    assertThat(KEYCLOAK.isEnabled(target.subject())).isFalse();
    assertThat(
            jdbcTemplate.queryForObject(
                "select email from persons where id = ?", String.class, target.person().id()))
        .isEqualTo(NEW_EMAIL);
    assertThat(auditEntriesAfter(beforeAudit))
        .extracting(row -> row.get("event_type"))
        .containsExactly("PERSON_UPDATED");
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void rejectsUnknownExpiredAndAlreadyUsedTokensGenericallyWithoutEffect() {
    SeededPerson target = seedPersonWithAccount(OLD_EMAIL, Profile.INTERVENANT, false, false);
    long beforeAudit = maxAuditSequence();

    EntityExchangeResult<String> unknown = confirm("jeton-inconnu");
    assertThat(unknown.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(unknown).path("code").asString()).isEqualTo("INVALID_EMAIL_CHANGE_TOKEN");

    Instant past = Instant.now().minusSeconds(60);
    seedRequestAt(target.person().id(), "expiree@example.test", target.subject(), TOKEN, past);
    EntityExchangeResult<String> expired = confirm(TOKEN);
    assertThat(expired.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(expired).path("code").asString()).isEqualTo("INVALID_EMAIL_CHANGE_TOKEN");
    assertThat(countRows("email_change_requests")).isZero();

    seedRequest(target.person().id(), NEW_EMAIL, target.subject(), TOKEN, expiryFromNow());
    EntityExchangeResult<String> first = confirm(TOKEN);
    assertThat(first.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    long afterFirst = maxAuditSequence();
    int activationsAfterFirst = KEYCLOAK.activationRequestCount();

    EntityExchangeResult<String> reused = confirm(TOKEN);
    assertThat(reused.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(reused).path("code").asString()).isEqualTo("INVALID_EMAIL_CHANGE_TOKEN");

    assertThat(
            jdbcTemplate.queryForObject(
                "select email from persons where id = ?", String.class, target.person().id()))
        .isEqualTo(NEW_EMAIL);
    assertThat(auditEntriesAfter(beforeAudit))
        .extracting(row -> row.get("event_type"))
        .containsExactly("PERSON_UPDATED");
    assertThat(auditEntriesAfter(afterFirst)).isEmpty();
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(activationsAfterFirst);
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void validatesTokenPresenceLengthAndMalformedRequestBodies() {
    long beforeAudit = maxAuditSequence();

    assertError(confirmRaw("{"), "INVALID_REQUEST", null);
    assertError(confirmRaw("{\"token\":{\"invalide\":true}}"), "INVALID_REQUEST", null);
    assertError(confirmRaw("{}"), "VALIDATION_ERROR", tuple("token", "REQUIRED"));
    assertError(confirmRaw("{\"token\":\"   \"}"), "VALIDATION_ERROR", tuple("token", "REQUIRED"));
    assertError(confirmRaw("{\"token\":null}"), "VALIDATION_ERROR", tuple("token", "REQUIRED"));
    assertError(
        confirmRaw("{\"token\":\"" + "a".repeat(EmailChangeToken.MAX_LENGTH + 1) + "\"}"),
        "VALIDATION_ERROR",
        tuple("token", "TOO_LONG"));

    assertThat(auditEntriesAfter(beforeAudit)).isEmpty();
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(countRows("session_revocations")).isZero();
  }

  @Test
  void refusesConflictWhenAddressWasTakenByAnotherPersonBetweenRequestAndConfirmation() {
    SeededPerson target = seedPersonWithAccount(OLD_EMAIL, Profile.INTERVENANT, false, false);
    seedRequest(target.person().id(), NEW_EMAIL, target.subject(), TOKEN, expiryFromNow());
    personRepository.save(Person.create("Autre", "Paul", BIRTH_DATE, NEW_EMAIL, null));
    long beforeAudit = maxAuditSequence();
    int activationsBefore = KEYCLOAK.activationRequestCount();

    EntityExchangeResult<String> response = confirm(TOKEN);

    assertThat(response.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_EMAIL_ALREADY_EXISTS");
    assertThat(
            jdbcTemplate.queryForObject(
                "select email from persons where id = ?", String.class, target.person().id()))
        .isEqualTo(OLD_EMAIL);
    assertThat(countRows("email_change_requests")).isEqualTo(1);
    assertThat(countRows("session_revocations")).isZero();
    assertThat(auditEntriesAfter(beforeAudit)).isEmpty();
    assertThat(KEYCLOAK.emailOf(target.subject())).isEqualTo(OLD_EMAIL);
    assertThat(KEYCLOAK.emailVerifiedOf(target.subject())).isFalse();
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(activationsBefore);
    assertThat(KEYCLOAK.logoutSubjects()).isEmpty();
  }

  @Test
  void refusesConflictWhenAddressIsHeldByForeignKeycloakUser() {
    SeededPerson target = seedPersonWithAccount(OLD_EMAIL, Profile.INTERVENANT, false, false);
    seedRequest(target.person().id(), NEW_EMAIL, target.subject(), TOKEN, expiryFromNow());
    String foreignSubject =
        identityProvider.createUser(new IdentityProviderUser(NEW_EMAIL, "Autre", "Utilisateur"));
    long beforeAudit = maxAuditSequence();

    EntityExchangeResult<String> response = confirm(TOKEN);

    assertThat(response.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_EMAIL_ALREADY_EXISTS");
    assertThat(KEYCLOAK.emailOf(foreignSubject)).isEqualTo(NEW_EMAIL);
    assertThat(KEYCLOAK.emailOf(target.subject())).isEqualTo(OLD_EMAIL);
    assertThat(KEYCLOAK.emailVerifiedOf(target.subject())).isFalse();
    assertThat(KEYCLOAK.logoutSubjects()).isEmpty();
    assertThat(countSessionRevocations(target.subject())).isZero();
    assertThat(countRows("email_change_requests")).isEqualTo(1);
    assertThat(auditEntriesAfter(beforeAudit)).isEmpty();
  }

  @Test
  void returns503WithoutDatabaseWriteOrTokenLossWhenKeycloakIsUnavailableThenAllowsRetry() {
    SeededPerson target = seedPersonWithAccount(OLD_EMAIL, Profile.INTERVENANT, false, false);
    seedRequest(target.person().id(), NEW_EMAIL, target.subject(), TOKEN, expiryFromNow());
    long beforeAudit = maxAuditSequence();
    KEYCLOAK.failAdminRequests(503);

    EntityExchangeResult<String> unavailable = confirm(TOKEN);

    assertThat(unavailable.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(body(unavailable).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(
            jdbcTemplate.queryForObject(
                "select email from persons where id = ?", String.class, target.person().id()))
        .isEqualTo(OLD_EMAIL);
    Map<String, Object> pending =
        jdbcTemplate.queryForMap(
            "select new_email, token_hash from email_change_requests where person_id = ?",
            target.person().id());
    assertThat(pending.get("new_email")).isEqualTo(NEW_EMAIL);
    assertThat(pending.get("token_hash")).isEqualTo(EmailChangeToken.hash(TOKEN));
    assertThat(auditEntriesAfter(beforeAudit)).isEmpty();
    assertThat(countRows("session_revocations")).isZero();
    assertThat(KEYCLOAK.emailOf(target.subject())).isEqualTo(OLD_EMAIL);
    assertThat(KEYCLOAK.emailVerifiedOf(target.subject())).isFalse();

    KEYCLOAK.failAdminRequests(0);
    EntityExchangeResult<String> retry = confirm(TOKEN);

    assertThat(retry.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(
            jdbcTemplate.queryForObject(
                "select email from persons where id = ?", String.class, target.person().id()))
        .isEqualTo(NEW_EMAIL);
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(auditEntriesAfter(beforeAudit))
        .extracting(row -> row.get("event_type"))
        .containsExactly("PERSON_UPDATED");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void invalidatesTokenWhenPersonIsAnonymizedWhileRequestIsPending() {
    seedAdministrator();
    SeededPerson target = seedPersonWithAccount(OLD_EMAIL, Profile.INTERVENANT, false, false);
    seedRequest(target.person().id(), NEW_EMAIL, target.subject(), TOKEN, expiryFromNow());

    client
        .post()
        .uri("/api/v1/persons/{id}/anonymize", target.person().id())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.validToken())
        .exchange()
        .expectStatus()
        .isOk();

    assertThat(countRows("email_change_requests")).isZero();
    long beforeConfirm = maxAuditSequence();
    EntityExchangeResult<String> response = confirm(TOKEN);

    assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(body(response).path("code").asString()).isEqualTo("INVALID_EMAIL_CHANGE_TOKEN");
    assertThat(auditEntriesAfter(beforeConfirm)).isEmpty();
    assertThat(KEYCLOAK.emailOf(target.subject())).isNotEqualTo(NEW_EMAIL);
    assertThat(
            jdbcTemplate.queryForObject(
                "select anonymized from persons where id = ?", Boolean.class, target.person().id()))
        .isTrue();
  }

  @Test
  void concurrentConfirmationsConsumeTheTokenOnlyOnce() throws Exception {
    SeededPerson target = seedPersonWithAccount(OLD_EMAIL, Profile.INTERVENANT, false, false);
    seedRequest(target.person().id(), NEW_EMAIL, target.subject(), TOKEN, expiryFromNow());
    long beforeAudit = maxAuditSequence();
    int activationsBefore = KEYCLOAK.activationRequestCount();
    int workers = 4;
    CountDownLatch ready = new CountDownLatch(workers);
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(workers);
    List<Future<Outcome>> futures = new ArrayList<>();
    try {
      for (int index = 0; index < workers; index++) {
        futures.add(
            executor.submit(() -> {
              RestTestClient threadClient =
                  RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
              ready.countDown();
              start.await();
              EntityExchangeResult<String> response =
                  threadClient
                      .post()
                      .uri("/api/v1/email-changes/confirm")
                      .contentType(MediaType.APPLICATION_JSON)
                      .body(confirmJson(TOKEN))
                      .exchange()
                      .expectBody(String.class)
                      .returnResult();
              String code =
                  response.getResponseBody() == null || response.getResponseBody().isBlank()
                      ? null
                      : json.readTree(response.getResponseBody()).path("code").asString();
              return new Outcome(response.getStatus().value(), code);
            }));
      }
      ready.await();
      start.countDown();
      List<Outcome> outcomes = new ArrayList<>();
      for (Future<Outcome> future : futures) {
        outcomes.add(future.get());
      }

      assertThat(outcomes).filteredOn(outcome -> outcome.status() == 204).hasSize(1);
      assertThat(outcomes)
          .filteredOn(outcome -> outcome.status() == 400)
          .hasSize(workers - 1)
          .allSatisfy(
              outcome -> assertThat(outcome.code()).isEqualTo("INVALID_EMAIL_CHANGE_TOKEN"));
    } finally {
      executor.shutdownNow();
    }

    assertThat(
            jdbcTemplate.queryForObject(
                "select email from persons where id = ?", String.class, target.person().id()))
        .isEqualTo(NEW_EMAIL);
    assertThat(countRows("email_change_requests")).isZero();
    assertThat(auditEntriesAfter(beforeAudit))
        .extracting(row -> row.get("event_type"))
        .containsExactly("PERSON_UPDATED");
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(activationsBefore + 1);
    assertThat(countSessionRevocations(target.subject())).isEqualTo(1);
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void exposesPublicConfirmationOperationInRuntimeOpenApiDocument() {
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
    JsonNode operation = document.path("paths").path("/api/v1/email-changes/confirm").path("post");

    assertThat(operation.path("operationId").asString()).isEqualTo("confirmEmailChange");
    assertThat(operation.has("security")).isTrue();
    assertThat(operation.path("security").isArray()).isTrue();
    assertThat(operation.path("security").size()).isZero();
    assertThat(
            operation
                .path("requestBody")
                .path("content")
                .path("application/json")
                .path("schema")
                .path("$ref")
                .asString())
        .endsWith("ConfirmEmailChangeRequest");
    for (String status : List.of("204", "400", "409", "503")) {
      assertThat(operation.path("responses").has(status)).as("response %s", status).isTrue();
    }
    JsonNode schemas = document.path("components").path("schemas");
    JsonNode requestSchema = schemas.path("ConfirmEmailChangeRequest");
    assertThat(requestSchema.path("properties").has("token")).isTrue();
    assertThat(requestSchema.path("required").toString()).contains("\"token\"");
    assertThat(schemas.path("ApiError").path("properties").path("code").path("enum").toString())
        .contains("INVALID_EMAIL_CHANGE_TOKEN");
    assertThat(
            schemas
                .path("ConfirmEmailChangeRequest")
                .path("properties")
                .path("token")
                .path("maxLength")
                .asInt())
        .isEqualTo(EmailChangeToken.MAX_LENGTH);
  }

  private void assertError(
      EntityExchangeResult<String> response,
      String expectedCode,
      org.assertj.core.groups.Tuple expectedFieldError) {
    assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    JsonNode error = body(response);
    assertThat(error.path("code").asString()).isEqualTo(expectedCode);
    if (expectedFieldError != null) {
      JsonNode detail = error.path("details").get(0);
      assertThat(tuple(detail.path("field").asString(), detail.path("code").asString()))
          .isEqualTo(expectedFieldError);
    }
  }

  private SeededPerson seedPersonWithAccount(
      String email, Profile profile, boolean invitationAccepted, boolean disabled) {
    Person person =
        personRepository.save(Person.create("Dupont", "Marie", BIRTH_DATE, email, null));
    String subject =
        identityProvider.createUser(new IdentityProviderUser(email, "Marie", "Dupont"));
    UserAccount account = UserAccount.create(person.id(), subject, Set.of(profile));
    if (invitationAccepted) {
      account = account.acceptInvitation();
    }
    if (disabled) {
      account = account.disable();
    }
    userAccountRepository.save(account);
    return new SeededPerson(person, account);
  }

  private void seedAdministrator() {
    Person admin =
        personRepository.save(
            Person.create("Admin", "Système", BIRTH_DATE, "administrateur@example.test", null));
    userAccountRepository.save(
        UserAccount.create(admin.id(), "unify-user", Set.of(Profile.ADMINISTRATEUR))
            .acceptInvitation());
  }

  private void seedRequest(
      UUID personId, String newEmail, String requestedBy, String token, Instant expiresAt) {
    seedRequestAt(personId, newEmail, requestedBy, token, expiresAt);
  }

  private void seedRequestAt(
      UUID personId, String newEmail, String requestedBy, String token, Instant expiresAt) {
    emailChangeRequests.save(
        EmailChangeRequest.reconstitute(
            UUID.randomUUID(),
            personId,
            newEmail,
            EmailChangeLanguage.FR,
            requestedBy,
            EmailChangeChannel.SELF_SERVICE,
            EmailChangeToken.hash(token),
            expiresAt.minus(Duration.ofHours(24)),
            expiresAt));
  }

  private static Instant expiryFromNow() {
    return Instant.now().plus(Duration.ofHours(24));
  }

  private EntityExchangeResult<String> confirm(String token) {
    return confirmRaw(confirmJson(token));
  }

  private EntityExchangeResult<String> confirmRaw(String body) {
    return client
        .post()
        .uri("/api/v1/email-changes/confirm")
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectBody(String.class)
        .returnResult();
  }

  private String confirmJson(String token) {
    return "{\"token\":\"" + token + "\"}";
  }

  private long countSessionRevocations(String subject) {
    Long count =
        jdbcTemplate.queryForObject(
            "select count(*) from session_revocations where subject = ?", Long.class, subject);
    return count == null ? 0L : count;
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

  private record SeededPerson(Person person, UserAccount account) {
    String subject() {
      return account.subject();
    }
  }

  private record Outcome(int status, String code) {}
}
