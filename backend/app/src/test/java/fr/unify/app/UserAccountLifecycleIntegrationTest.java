package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AuditChainVerification;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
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
class UserAccountLifecycleIntegrationTest {

  private static final String ADMIN_SUBJECT = "subject-lifecycle-admin";
  private static final String ADMIN_EMAIL = "admin.lifecycle@example.test";
  private static final TestIdentityServer IDENTITY = new TestIdentityServer();
  private static final KeycloakAdminStub KEYCLOAK = new KeycloakAdminStub();
  private static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
    registry.add("unify.identity.keycloak.admin-url", KEYCLOAK::baseUrl);
    registry.add("unify.identity.keycloak.client-secret", () -> "backend-secret");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", IDENTITY::issuer);
    registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", IDENTITY::jwkSetUri);
  }

  @AfterAll
  static void closeServers() {
    IDENTITY.close();
    KEYCLOAK.close();
    OTLP.close();
  }

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PersonRepository personRepository;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private VerifyAuditChainUseCase verifyAuditChainUseCase;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    jdbcTemplate.update("delete from user_account_profiles");
    jdbcTemplate.update("delete from user_accounts");
    jdbcTemplate.update("delete from audit_logs");
    jdbcTemplate.update("delete from persons");
    KEYCLOAK.reset();
    Person admin =
        personRepository.save(
            Person.create("Admin", "Cycle", LocalDate.of(1980, 1, 1), ADMIN_EMAIL, null));
    userAccountRepository.save(
        UserAccount.create(admin.id(), ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR))
            .acceptInvitation());
  }

  @Test
  void appliesMigrationV10AndAuditsAccountCreationAndInvitation() {
    Integer migrationApplied =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '10' and success = true",
            Integer.class);
    String eventTypeConstraint =
        jdbcTemplate.queryForObject(
            """
            select pg_get_constraintdef(c.oid)
            from pg_constraint c
            join pg_class t on t.oid = c.conrelid
            where t.relname = 'audit_logs' and c.conname = 'ck_audit_logs_event_type'
            """,
            String.class);

    assertThat(migrationApplied).isEqualTo(1);
    assertThat(eventTypeConstraint)
        .contains(
            "ACCOUNT_CREATED",
            "ACCOUNT_PROFILES_CHANGED",
            "ACCOUNT_DISABLED",
            "ACCOUNT_REACTIVATED",
            "ACCOUNT_SESSIONS_REVOKED");

    InvitedAccount target =
        inviteAndAccept("Dupont", "Marie", "marie.dupont@example.test", "[\"ELEVE_ADHERENT\"]");

    List<String> eventTypes =
        jdbcTemplate.queryForList(
            "select event_type from audit_logs order by sequence", String.class);
    assertThat(eventTypes)
        .containsExactly("ACCOUNT_CREATED", "INVITATION_SENT", "INVITATION_ACCEPTED");
    Map<String, Object> created =
        jdbcTemplate.queryForMap(
            "select actor, person_pseudonym, details from audit_logs"
                + " where event_type = 'ACCOUNT_CREATED'");
    assertThat(created.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat((String) created.get("person_pseudonym")).isNotBlank();
    assertThat(details(created).path("profiles").asString()).isEqualTo("ELEVE_ADHERENT");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
    assertThat(target.subject()).isNotBlank();
  }

  @Test
  void assignsAndRemovesProfilesWithImmediateEffectivePermissionsAndMandatoryMfa() {
    InvitedAccount target =
        inviteAndAccept("Martin", "Paul", "paul.martin@example.test", "[\"INTERVENANT\"]");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String targetToken = IDENTITY.tokenFor(target.subject());

    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();

    long beforeAssign = maxSequence();
    JsonNode assigned =
        body(
            client
                .post()
                .uri("/api/v1/persons/{personId}/account/profiles", target.personId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"profile\":\"ADMINISTRATEUR\"}")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(assigned.path("status").asString()).isEqualTo("ACTIVE");
    assertThat(assigned.path("profiles").toString())
        .isEqualTo("[\"ADMINISTRATEUR\",\"INTERVENANT\",\"ELEVE_ADHERENT\"]");
    assertThat(KEYCLOAK.requiredActions(target.subject())).contains("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.logoutSubjects()).containsExactly(target.subject());

    Map<String, Object> assignAudit = singleEntryAfter(beforeAssign);
    assertThat(assignAudit.get("event_type")).isEqualTo("ACCOUNT_PROFILES_CHANGED");
    assertThat(assignAudit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat((String) assignAudit.get("person_pseudonym")).isNotBlank();
    JsonNode assignDetails = details(assignAudit);
    assertThat(assignDetails.path("profile").asString()).isEqualTo("ADMINISTRATEUR");
    assertThat(assignDetails.path("change").asString()).isEqualTo("ASSIGNED");
    assertThat(assignDetails.path("before").asString()).isEqualTo("INTERVENANT,ELEVE_ADHERENT");
    assertThat(assignDetails.path("after").asString())
        .isEqualTo("ADMINISTRATEUR,INTERVENANT,ELEVE_ADHERENT");

    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isOk();

    long beforeConflict = maxSequence();
    EntityExchangeResult<String> alreadyAssigned =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/profiles", target.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profile\":\"INTERVENANT\"}")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(alreadyAssigned).path("code").asString()).isEqualTo("PROFILE_ALREADY_ASSIGNED");
    assertThat(maxSequence()).isEqualTo(beforeConflict);

    long beforeRemove = maxSequence();
    JsonNode removed =
        body(
            client
                .delete()
                .uri(
                    "/api/v1/persons/{personId}/account/profiles/ADMINISTRATEUR", target.personId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(removed.path("profiles").toString())
        .isEqualTo("[\"INTERVENANT\",\"ELEVE_ADHERENT\"]");
    Map<String, Object> removeAudit = singleEntryAfter(beforeRemove);
    assertThat(removeAudit.get("event_type")).isEqualTo("ACCOUNT_PROFILES_CHANGED");
    JsonNode removeDetails = details(removeAudit);
    assertThat(removeDetails.path("profile").asString()).isEqualTo("ADMINISTRATEUR");
    assertThat(removeDetails.path("change").asString()).isEqualTo("REMOVED");
    assertThat(removeDetails.path("before").asString())
        .isEqualTo("ADMINISTRATEUR,INTERVENANT,ELEVE_ADHERENT");
    assertThat(removeDetails.path("after").asString()).isEqualTo("INTERVENANT,ELEVE_ADHERENT");

    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();

    EntityExchangeResult<String> selfService =
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account/profiles/ELEVE_ADHERENT", target.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(selfService).path("code").asString())
        .isEqualTo("SELF_SERVICE_PROFILE_REQUIRED");
    assertThat(profilesOf(target.personId())).contains("ELEVE_ADHERENT");

    EntityExchangeResult<String> notAssigned =
        client
            .delete()
            .uri(
                "/api/v1/persons/{personId}/account/profiles/PARENT_RESPONSABLE_LEGAL",
                target.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(notAssigned).path("code").asString()).isEqualTo("PROFILE_NOT_ASSIGNED");

    InvitedAccount simple =
        inviteAndAccept("Petit", "Léa", "lea.petit@example.test", "[\"INTERVENANT\"]");
    assertThat(KEYCLOAK.requiredActions(simple.subject())).doesNotContain("CONFIGURE_TOTP");
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/profiles", simple.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profile\":\"PARENT_RESPONSABLE_LEGAL\"}")
        .exchange()
        .expectStatus()
        .isOk();
    assertThat(KEYCLOAK.requiredActions(simple.subject())).doesNotContain("CONFIGURE_TOTP");

    long beforeFailure = maxSequence();
    KEYCLOAK.failAdminRequests(503);
    EntityExchangeResult<String> unavailable =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/profiles", simple.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profile\":\"PERSONNEL_ADMINISTRATIF\"}")
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unavailable).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(maxSequence()).isEqualTo(beforeFailure);
    assertThat(profilesOf(simple.personId()))
        .containsExactlyInAnyOrder("INTERVENANT", "ELEVE_ADHERENT", "PARENT_RESPONSABLE_LEGAL");
    assertThat(KEYCLOAK.logoutSubjects()).containsExactly(target.subject());
    KEYCLOAK.reset();

    AuditChainVerification verification = verifyAuditChainUseCase.verify();
    assertThat(verification.valid()).isTrue();
  }

  @Test
  void deactivatesAccountInKeycloakAndApplicationThenReactivatesIt() {
    InvitedAccount target =
        inviteAndAccept("Durand", "Luc", "luc.durand@example.test", "[\"INTERVENANT\"]");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String targetToken = IDENTITY.tokenFor(target.subject());

    client
        .get()
        .uri("/api/v1/me")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isOk();

    long beforeDeactivate = maxSequence();
    JsonNode deactivated =
        body(
            client
                .post()
                .uri("/api/v1/persons/{personId}/account/deactivate", target.personId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(deactivated.path("status").asString()).isEqualTo("DISABLED");
    assertThat(
            jdbcTemplate.queryForObject(
                "select status from user_accounts where person_id = ?",
                String.class,
                target.personId()))
        .isEqualTo("DISABLED");
    assertThat(KEYCLOAK.isEnabled(target.subject())).isFalse();
    assertThat(KEYCLOAK.logoutSubjects()).contains(target.subject());

    Map<String, Object> deactivateAudit = singleEntryAfter(beforeDeactivate);
    assertThat(deactivateAudit.get("event_type")).isEqualTo("ACCOUNT_DISABLED");
    assertThat(deactivateAudit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat((String) deactivateAudit.get("person_pseudonym")).isNotBlank();
    assertThat(details(deactivateAudit).path("profiles").asString())
        .isEqualTo("INTERVENANT,ELEVE_ADHERENT");

    EntityExchangeResult<String> meWhileDisabled =
        client
            .get()
            .uri("/api/v1/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(meWhileDisabled).path("code").asString()).isEqualTo("ACCESS_DENIED");
    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    Map<String, Object> deniedAudit =
        jdbcTemplate.queryForMap(
            "select details from audit_logs where event_type = 'ACCESS_DENIED'"
                + " order by sequence desc limit 1");
    assertThat(details(deniedAudit).path("reason").asString()).isEqualTo("ACCOUNT_DISABLED");

    long beforeDuplicateDeactivate = maxSequence();
    int logoutsBefore = KEYCLOAK.logoutSubjects().size();
    EntityExchangeResult<String> alreadyDisabled =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/deactivate", target.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(alreadyDisabled).path("code").asString()).isEqualTo("ACCOUNT_ALREADY_DISABLED");
    assertThat(KEYCLOAK.logoutSubjects()).hasSize(logoutsBefore);
    assertThat(maxSequence()).isEqualTo(beforeDuplicateDeactivate);

    long beforeReactivate = maxSequence();
    JsonNode reactivated =
        body(
            client
                .post()
                .uri("/api/v1/persons/{personId}/account/reactivate", target.personId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(reactivated.path("status").asString()).isEqualTo("ACTIVE");
    assertThat(KEYCLOAK.isEnabled(target.subject())).isTrue();
    Map<String, Object> reactivateAudit = singleEntryAfter(beforeReactivate);
    assertThat(reactivateAudit.get("event_type")).isEqualTo("ACCOUNT_REACTIVATED");
    assertThat(reactivateAudit.get("actor")).isEqualTo(ADMIN_SUBJECT);

    client
        .get()
        .uri("/api/v1/me")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isOk();

    EntityExchangeResult<String> alreadyActive =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/reactivate", target.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(alreadyActive).path("code").asString()).isEqualTo("ACCOUNT_ALREADY_ACTIVE");

    client
        .post()
        .uri("/api/v1/persons/{personId}/account/deactivate", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    assertThat(KEYCLOAK.isEnabled(target.subject())).isTrue();

    long beforeOutage = maxSequence();
    KEYCLOAK.failAdminRequests(503);
    EntityExchangeResult<String> unavailable =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/deactivate", target.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unavailable).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(
            jdbcTemplate.queryForObject(
                "select status from user_accounts where person_id = ?",
                String.class,
                target.personId()))
        .isEqualTo("ACTIVE");
    assertThat(maxSequence()).isEqualTo(beforeOutage);
    KEYCLOAK.reset();

    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void revokesActiveSessionsImmediatelyThroughKeycloakAdminApi() {
    InvitedAccount target =
        inviteAndAccept("Moreau", "Hugo", "hugo.moreau@example.test", "[\"ELEVE_ADHERENT\"]");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);

    long beforeRevoke = maxSequence();
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/sessions/revoke", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(KEYCLOAK.logoutSubjects()).containsExactly(target.subject());
    Map<String, Object> revokeAudit = singleEntryAfter(beforeRevoke);
    assertThat(revokeAudit.get("event_type")).isEqualTo("ACCOUNT_SESSIONS_REVOKED");
    assertThat(revokeAudit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat((String) revokeAudit.get("person_pseudonym")).isNotBlank();

    long beforeFailure = maxSequence();
    KEYCLOAK.failAdminRequests(503);
    EntityExchangeResult<String> unavailable =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/sessions/revoke", target.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unavailable).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(maxSequence()).isEqualTo(beforeFailure);
    KEYCLOAK.reset();

    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void restrictsLifecycleOperationsToAdministratorsAndValidatesRequests() {
    InvitedAccount target =
        inviteAndAccept("Leroy", "Chloé", "chloe.leroy@example.test", "[\"INTERVENANT\"]");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String targetToken = IDENTITY.tokenFor(target.subject());

    client
        .post()
        .uri("/api/v1/persons/{personId}/account/profiles", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profile\":\"PARENT_RESPONSABLE_LEGAL\"}")
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .delete()
        .uri("/api/v1/persons/{personId}/account/profiles/INTERVENANT", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/deactivate", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/reactivate", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/sessions/revoke", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();

    assertThat(KEYCLOAK.logoutSubjects()).isEmpty();
    assertThat(KEYCLOAK.isEnabled(target.subject())).isTrue();
    assertThat(profilesOf(target.personId()))
        .containsExactlyInAnyOrder("INTERVENANT", "ELEVE_ADHERENT");
    assertThat(
            jdbcTemplate.queryForList(
                "select details from audit_logs where event_type = 'ACCESS_DENIED'", String.class))
        .anySatisfy(details -> assertThat(details).contains("identity/account/UPDATE"));

    UUID missingPersonId = UUID.randomUUID();
    assertAccountNotFound(
        body(
            client
                .post()
                .uri("/api/v1/persons/{personId}/account/profiles", missingPersonId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"profile\":\"INTERVENANT\"}")
                .exchange()
                .expectStatus()
                .isNotFound()
                .expectBody(String.class)
                .returnResult()));
    assertAccountNotFound(
        body(
            client
                .delete()
                .uri("/api/v1/persons/{personId}/account/profiles/INTERVENANT", missingPersonId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isNotFound()
                .expectBody(String.class)
                .returnResult()));
    for (String operation : List.of("deactivate", "reactivate", "sessions/revoke")) {
      assertAccountNotFound(
          body(
              client
                  .post()
                  .uri("/api/v1/persons/{personId}/account/" + operation, missingPersonId)
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                  .exchange()
                  .expectStatus()
                  .isNotFound()
                  .expectBody(String.class)
                  .returnResult()));
    }

    EntityExchangeResult<String> missingProfile =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/profiles", target.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode validation = body(missingProfile);
    assertThat(validation.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(validation.path("details").get(0).path("field").asString()).isEqualTo("profile");
    assertThat(validation.path("details").get(0).path("code").asString()).isEqualTo("REQUIRED");

    client
        .post()
        .uri("/api/v1/persons/{personId}/account/profiles", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profile\":\"INCONNU\"}")
        .exchange()
        .expectStatus()
        .isBadRequest();
    client
        .delete()
        .uri("/api/v1/persons/{personId}/account/profiles/INCONNU", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .exchange()
        .expectStatus()
        .isBadRequest();

    client
        .post()
        .uri("/api/v1/persons/{personId}/account/sessions/revoke", target.personId())
        .exchange()
        .expectStatus()
        .isUnauthorized();

    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void deletesAccountInKeycloakAndApplicationAndKeepsAuditChainReadable() {
    InvitedAccount target =
        inviteAndAccept("Lefevre", "Nina", "nina.lefevre@example.test", "[\"INTERVENANT\"]");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String targetToken = IDENTITY.tokenFor(target.subject());

    client
        .delete()
        .uri("/api/v1/persons/{personId}/account", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    assertThat(KEYCLOAK.deletedSubjects()).isEmpty();
    assertThat(userAccountRepository.findByPersonId(target.personId())).isPresent();

    List<Map<String, Object>> auditBefore = auditSnapshot();
    long beforeDelete = maxSequence();
    client
        .delete()
        .uri("/api/v1/persons/{personId}/account", target.personId())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(KEYCLOAK.deletedSubjects()).containsExactly(target.subject());
    assertThat(KEYCLOAK.isEnabled(target.subject())).isFalse();
    assertThat(userAccountRepository.findByPersonId(target.personId())).isEmpty();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from user_account_profiles p"
                    + " left join user_accounts a on a.id = p.user_account_id"
                    + " where a.id is null",
                Integer.class))
        .isZero();

    Map<String, Object> deleteAudit = singleEntryAfter(beforeDelete);
    assertThat(deleteAudit.get("event_type")).isEqualTo("ACCOUNT_DELETED");
    assertThat(deleteAudit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat((String) deleteAudit.get("person_pseudonym")).isNotBlank();
    assertThat(details(deleteAudit).path("profiles").asString())
        .isEqualTo("INTERVENANT,ELEVE_ADHERENT");
    List<Map<String, Object>> auditAfter = auditSnapshot();
    assertThat(auditAfter.subList(0, auditBefore.size())).isEqualTo(auditBefore);
    assertThat(auditAfter).hasSize(auditBefore.size() + 1);

    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    EntityExchangeResult<String> meAfterDeletion =
        client
            .get()
            .uri("/api/v1/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + targetToken)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(meAfterDeletion).path("code").asString()).isEqualTo("ACCOUNT_NOT_FOUND");

    EntityExchangeResult<String> deleteAgain =
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account", target.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(deleteAgain).path("code").asString()).isEqualTo("ACCOUNT_NOT_FOUND");

    KEYCLOAK.reset();
    InvitedAccount other =
        inviteAndAccept("Girard", "Emilie", "emilie.girard@example.test", "[\"ELEVE_ADHERENT\"]");
    long beforeOutage = maxSequence();
    KEYCLOAK.failAdminRequests(503);
    EntityExchangeResult<String> unavailable =
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account", other.personId())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unavailable).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(userAccountRepository.findByPersonId(other.personId())).isPresent();
    assertThat(maxSequence()).isEqualTo(beforeOutage);
    KEYCLOAK.reset();

    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void anonymizesPersonAndScrubsLinkedKeycloakAccountIdentity() {
    InvitedAccount target =
        inviteAndAccept("Roux", "Alice", "alice.roux@example.test", "[\"INTERVENANT\"]");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long beforeAnonymize = maxSequence();

    JsonNode anonymized =
        body(
            client
                .post()
                .uri("/api/v1/persons/{id}/anonymize", target.personId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());

    String anonymousEmail = anonymized.path("email").asString();
    assertThat(anonymousEmail)
        .isNotBlank()
        .isNotEqualTo("alice.roux@example.test")
        .matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    assertThat(anonymized.path("lastName").asString()).isNotBlank().isNotEqualTo("Roux");
    assertThat(anonymized.path("firstName").asString()).isNotBlank().isNotEqualTo("Alice");
    assertThat(anonymized.path("birthDate").asString()).isNotEqualTo("1992-04-15");
    assertThat(anonymized.path("phone").isNull()).isTrue();
    assertThat(personRepository.findById(target.personId()).orElseThrow().email())
        .isEqualTo(anonymousEmail);
    assertThat(KEYCLOAK.usernameOf(target.subject())).isEqualTo(anonymousEmail);
    assertThat(KEYCLOAK.emailOf(target.subject())).isEqualTo(anonymousEmail);
    assertThat(KEYCLOAK.firstNameOf(target.subject())).isEqualTo("Anonymisé");
    assertThat(KEYCLOAK.lastNameOf(target.subject())).isEqualTo("Anonymisé");

    Map<String, Object> anonymizeAudit = singleEntryAfter(beforeAnonymize);
    assertThat(anonymizeAudit.get("event_type")).isEqualTo("PERSON_ANONYMIZED");
    assertThat(anonymizeAudit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat((String) anonymizeAudit.get("person_pseudonym")).isNotBlank();
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void exposesAccountLifecycleOperationsInRuntimeOpenApiDocument() {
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
    JsonNode paths = document.path("paths");
    assertThat(
            paths
                .path("/api/v1/persons/{personId}/account/profiles")
                .path("post")
                .path("operationId")
                .asString())
        .isEqualTo("assignProfile");
    assertThat(
            paths
                .path("/api/v1/persons/{personId}/account/profiles/{profile}")
                .path("delete")
                .path("operationId")
                .asString())
        .isEqualTo("removeProfile");
    assertThat(
            paths
                .path("/api/v1/persons/{personId}/account/deactivate")
                .path("post")
                .path("operationId")
                .asString())
        .isEqualTo("deactivateUserAccount");
    assertThat(
            paths
                .path("/api/v1/persons/{personId}/account/reactivate")
                .path("post")
                .path("operationId")
                .asString())
        .isEqualTo("reactivateUserAccount");
    assertThat(
            paths
                .path("/api/v1/persons/{personId}/account/sessions/revoke")
                .path("post")
                .path("operationId")
                .asString())
        .isEqualTo("revokeUserAccountSessions");
    assertThat(
            paths
                .path("/api/v1/persons/{personId}/account")
                .path("delete")
                .path("operationId")
                .asString())
        .isEqualTo("deleteUserAccount");
    assertThat(document.path("components").path("schemas").has("AssignProfileRequest")).isTrue();
    assertThat(document.path("components").path("schemas").has("UserAccountResponse")).isTrue();
  }

  private record InvitedAccount(UUID personId, String subject) {}

  private InvitedAccount inviteAndAccept(
      String lastName, String firstName, String email, String profilesJson) {
    Person person =
        personRepository.save(
            Person.create(lastName, firstName, LocalDate.of(1992, 4, 15), email, null));
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    EntityExchangeResult<String> invited =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", person.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":" + profilesJson + "}")
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();
    assertThat(invited.getResponseBody()).isNotBlank();
    String subject = KEYCLOAK.subjectFor(email);
    assertThat(subject).isNotBlank();
    client
        .get()
        .uri("/api/v1/me")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(subject))
        .exchange()
        .expectStatus()
        .isOk();
    return new InvitedAccount(person.id(), subject);
  }

  private long maxSequence() {
    Long sequence =
        jdbcTemplate.queryForObject(
            "select coalesce(max(sequence), 0) from audit_logs", Long.class);
    return sequence == null ? 0L : sequence;
  }

  private List<Map<String, Object>> auditSnapshot() {
    return jdbcTemplate.queryForList(
        "select sequence, occurred_at, actor, event_type, person_pseudonym, correlation_id,"
            + " details, previous_hash, entry_hash from audit_logs order by sequence");
  }

  private Map<String, Object> singleEntryAfter(long sequence) {
    Integer count =
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where sequence > ?", Integer.class, sequence);
    assertThat(count).isEqualTo(1);
    return jdbcTemplate.queryForMap(
        "select sequence, event_type, actor, person_pseudonym, details from audit_logs"
            + " where sequence > ?",
        sequence);
  }

  private JsonNode details(Map<String, Object> entry) {
    return json.readTree(String.valueOf(entry.get("details")));
  }

  private static void assertAccountNotFound(JsonNode body) {
    assertThat(body.path("code").asString()).isEqualTo("ACCOUNT_NOT_FOUND");
  }

  private List<String> profilesOf(UUID personId) {
    return jdbcTemplate.queryForList(
        """
        select up.profile from user_account_profiles up
        join user_accounts a on a.id = up.user_account_id
        where a.person_id = ?
        """,
        String.class,
        personId);
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
