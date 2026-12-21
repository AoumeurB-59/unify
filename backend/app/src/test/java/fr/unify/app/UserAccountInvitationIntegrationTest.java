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
class UserAccountInvitationIntegrationTest {

  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final String ADMIN_EMAIL = "admin.premier@example.test";
  private static final String INTERVENANT_SUBJECT = "subject-intervenant";
  private static final String INTERVENANT_EMAIL = "intervenant.existant@example.test";
  private static final TestIdentityServer IDENTITY = new TestIdentityServer();
  private static final InvitationKeycloakStub KEYCLOAK = new InvitationKeycloakStub();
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
            Person.create("Admin", "Premier", LocalDate.of(1980, 1, 1), ADMIN_EMAIL, null));
    userAccountRepository.save(
        UserAccount.create(admin.id(), ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR))
            .acceptInvitation());
  }

  @Test
  void invitesUserThroughKeycloakAuditsInvitationAndAcceptsItOnFirstLogin() {
    Integer migrationApplied =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '9' and success = true",
            Integer.class);
    assertThat(migrationApplied).isEqualTo(1);
    Person target = createPerson("Dupont", "Marie", "marie.dupont@example.test");

    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(ADMIN_SUBJECT))
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\",\"PARENT_RESPONSABLE_LEGAL\"]}")
            .exchange()
            .expectStatus()
            .isCreated()
            .expectHeader()
            .location("/api/v1/persons/" + target.id() + "/account")
            .expectBody(String.class)
            .returnResult();

    String subject = KEYCLOAK.subjectFor("marie.dupont@example.test");
    assertThat(subject).isNotBlank();
    JsonNode body = body(response);
    assertThat(body.path("personId").asString()).isEqualTo(target.id().toString());
    assertThat(body.path("status").asString()).isEqualTo("ACTIVE");
    assertThat(body.path("invitationStatus").asString()).isEqualTo("PENDING");
    assertThat(body.path("profiles").toString())
        .isEqualTo("[\"INTERVENANT\",\"ELEVE_ADHERENT\",\"PARENT_RESPONSABLE_LEGAL\"]");
    assertThat(body.path("createdAt").isString()).isTrue();

    Map<String, Object> account =
        jdbcTemplate.queryForMap(
            "select subject, status, invitation_status from user_accounts where person_id = ?",
            target.id());
    assertThat(account.get("subject")).isEqualTo(subject);
    assertThat(account.get("status")).isEqualTo("ACTIVE");
    assertThat(account.get("invitation_status")).isEqualTo("PENDING");
    List<String> profiles =
        jdbcTemplate.queryForList(
            """
            select up.profile from user_account_profiles up
            join user_accounts a on a.id = up.user_account_id
            where a.person_id = ?
            """,
            String.class,
            target.id());
    assertThat(profiles)
        .containsExactlyInAnyOrder("INTERVENANT", "ELEVE_ADHERENT", "PARENT_RESPONSABLE_LEGAL");

    assertThat(KEYCLOAK.createUserCount()).isEqualTo(1);
    JsonNode created = json.readTree(KEYCLOAK.createdUserBodies().getFirst());
    assertThat(created.path("username").asString()).isEqualTo("marie.dupont@example.test");
    assertThat(created.path("email").asString()).isEqualTo("marie.dupont@example.test");
    assertThat(created.path("firstName").asString()).isEqualTo("Marie");
    assertThat(created.path("lastName").asString()).isEqualTo("Dupont");
    assertThat(created.path("enabled").asBoolean()).isTrue();
    assertThat(created.path("emailVerified").asBoolean()).isFalse();
    assertThat(created.path("requiredActions").toString())
        .contains("UPDATE_PASSWORD", "VERIFY_EMAIL");
    assertThat(created.has("credentials")).isFalse();
    assertThat(created.has("password")).isFalse();
    assertThat(KEYCLOAK.requiredActions(subject)).doesNotContain("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.activationSubjects()).containsExactly(subject);
    assertThat(KEYCLOAK.activationBodies().getFirst()).contains("UPDATE_PASSWORD", "VERIFY_EMAIL");

    Map<String, Object> invitationAudit = lastAuditEntry();
    assertThat(invitationAudit.get("event_type")).isEqualTo("INVITATION_SENT");
    assertThat(invitationAudit.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat((String) invitationAudit.get("person_pseudonym")).isNotBlank();
    assertThat(auditDetailsProfiles(invitationAudit))
        .isEqualTo("INTERVENANT,ELEVE_ADHERENT,PARENT_RESPONSABLE_LEGAL");

    EntityExchangeResult<String> accountResponse =
        client
            .get()
            .uri("/api/v1/persons/{personId}/account", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(ADMIN_SUBJECT))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(accountResponse).path("invitationStatus").asString()).isEqualTo("PENDING");

    client
        .get()
        .uri("/api/v1/me")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(subject))
        .exchange()
        .expectStatus()
        .isOk();

    assertThat(
            jdbcTemplate.queryForObject(
                "select invitation_status from user_accounts where person_id = ?",
                String.class,
                target.id()))
        .isEqualTo("ACCEPTED");
    Map<String, Object> acceptedAudit = lastAuditEntry();
    assertThat(acceptedAudit.get("event_type")).isEqualTo("INVITATION_ACCEPTED");
    assertThat(acceptedAudit.get("actor")).isEqualTo(subject);
    assertThat(acceptedAudit.get("person_pseudonym"))
        .isEqualTo(invitationAudit.get("person_pseudonym"));
    assertThat(auditDetailsProfiles(acceptedAudit))
        .isEqualTo("INTERVENANT,ELEVE_ADHERENT,PARENT_RESPONSABLE_LEGAL");

    EntityExchangeResult<String> resend =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/invitation/resend", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(ADMIN_SUBJECT))
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(resend).path("code").asString()).isEqualTo("INVITATION_ALREADY_ACCEPTED");
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(1);

    AuditChainVerification verification = verifyAuditChainUseCase.verify();
    assertThat(verification.valid()).isTrue();
    assertThat(verification.checkedEntries()).isEqualTo(3);
    List<String> eventTypes =
        jdbcTemplate.queryForList(
            "select event_type from audit_logs order by sequence", String.class);
    assertThat(eventTypes)
        .containsExactly("ACCOUNT_CREATED", "INVITATION_SENT", "INVITATION_ACCEPTED");
  }

  @Test
  void requiresMfaTotpForPrivilegedProfilesAtFirstLogin() {
    Person target = createPerson("Martin", "Paul", "paul.martin@example.test");

    client
        .post()
        .uri("/api/v1/persons/{personId}/account", target.id())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(ADMIN_SUBJECT))
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profiles\":[\"PERSONNEL_ADMINISTRATIF\"]}")
        .exchange()
        .expectStatus()
        .isCreated();

    String subject = KEYCLOAK.subjectFor("paul.martin@example.test");
    assertThat(KEYCLOAK.requiredActions(subject))
        .containsExactlyInAnyOrder("UPDATE_PASSWORD", "VERIFY_EMAIL", "CONFIGURE_TOTP");
    assertThat(KEYCLOAK.activationBodies().getFirst()).contains("UPDATE_PASSWORD", "VERIFY_EMAIL");
    assertThat(auditDetailsProfiles(lastAuditEntry()))
        .isEqualTo("PERSONNEL_ADMINISTRATIF,ELEVE_ADHERENT");
  }

  @Test
  void refusesSecondInvitationAndResendsPendingInvitation() {
    Person target = createPerson("Durand", "Luc", "luc.durand@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);

    client
        .post()
        .uri("/api/v1/persons/{personId}/account", target.id())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profiles\":[\"INTERVENANT\"]}")
        .exchange()
        .expectStatus()
        .isCreated();

    EntityExchangeResult<String> second =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"PARENT_RESPONSABLE_LEGAL\"]}")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(second).path("code").asString()).isEqualTo("ACCOUNT_ALREADY_EXISTS_FOR_PERSON");
    assertThat(KEYCLOAK.createUserCount()).isEqualTo(1);
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from user_accounts where person_id = ?",
                Integer.class,
                target.id()))
        .isEqualTo(1);

    String subject = KEYCLOAK.subjectFor("luc.durand@example.test");
    EntityExchangeResult<String> resent =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/invitation/resend", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(resent).path("invitationStatus").asString()).isEqualTo("PENDING");
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(2);
    assertThat(KEYCLOAK.activationSubjects()).containsExactly(subject, subject);

    List<String> eventTypes =
        jdbcTemplate.queryForList(
            "select event_type from audit_logs order by sequence", String.class);
    assertThat(eventTypes)
        .containsExactly("ACCOUNT_CREATED", "INVITATION_SENT", "INVITATION_RESENT");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  @Test
  void validatesRequestRestrictsToAdministratorAndHandlesMissingPerson() {
    Person target = createPerson("Leroy", "Chloé", "chloe.leroy@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);

    EntityExchangeResult<String> empty =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[]}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode emptyBody = body(empty);
    assertThat(emptyBody.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(emptyBody.path("details").get(0).path("field").asString()).isEqualTo("profiles");
    assertThat(emptyBody.path("details").get(0).path("code").asString()).isEqualTo("REQUIRED");

    EntityExchangeResult<String> malformed =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INCONNU\"]}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(malformed).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> missingPerson =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", java.util.UUID.randomUUID())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\"]}")
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(missingPerson).path("code").asString()).isEqualTo("PERSON_NOT_FOUND");

    Person intervenant = createPerson("Petit", "Léa", INTERVENANT_EMAIL);
    userAccountRepository.save(
        UserAccount.create(intervenant.id(), INTERVENANT_SUBJECT, Set.of(Profile.INTERVENANT))
            .acceptInvitation());
    String intervenantToken = IDENTITY.tokenFor(INTERVENANT_SUBJECT);

    client
        .post()
        .uri("/api/v1/persons/{personId}/account", target.id())
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profiles\":[\"INTERVENANT\"]}")
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client
        .post()
        .uri("/api/v1/persons/{personId}/account", target.id())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profiles\":[\"INTERVENANT\"]}")
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .get()
        .uri("/api/v1/persons/{personId}/account", target.id())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/invitation/resend", target.id())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    assertThat(KEYCLOAK.createUserCount()).isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from user_accounts where person_id = ?",
                Integer.class,
                target.id()))
        .isZero();
  }

  @Test
  void leavesNoAccountWhenKeycloakIsUnavailableOrActivationEmailFails() {
    Person target = createPerson("Moreau", "Hugo", "hugo.moreau@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);

    KEYCLOAK.failAdminRequests(503);
    EntityExchangeResult<String> unavailable =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\"]}")
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult();
    JsonNode unavailableBody = body(unavailable);
    assertThat(unavailableBody.path("code").asString()).isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(unavailableBody.path("message").asString()).contains("indisponible");
    assertThat(accountCount(target)).isZero();
    assertThat(auditCount()).isZero();

    KEYCLOAK.reset();
    KEYCLOAK.failActivation(true);
    EntityExchangeResult<String> emailFailed =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", target.id())
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\"]}")
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(emailFailed).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(KEYCLOAK.createUserCount()).isEqualTo(1);
    assertThat(accountCount(target)).isZero();
    assertThat(auditCount()).isZero();
  }

  @Test
  void exposesInvitationOperationsInRuntimeOpenApiDocument() {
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
    JsonNode accountPath = document.path("paths").path("/api/v1/persons/{personId}/account");
    assertThat(accountPath.path("post").path("operationId").asString())
        .isEqualTo("inviteUserAccount");
    assertThat(accountPath.path("get").path("operationId").asString()).isEqualTo("getUserAccount");
    assertThat(
            document
                .path("paths")
                .path("/api/v1/persons/{personId}/account/invitation/resend")
                .path("post")
                .path("operationId")
                .asString())
        .isEqualTo("resendInvitation");
    assertThat(document.path("components").path("schemas").has("UserAccountResponse")).isTrue();
    assertThat(document.path("components").path("schemas").has("InviteUserAccountRequest"))
        .isTrue();
  }

  private Person createPerson(String lastName, String firstName, String email) {
    return personRepository.save(
        Person.create(lastName, firstName, LocalDate.of(1990, 5, 12), email, null));
  }

  private int accountCount(Person person) {
    Integer count =
        jdbcTemplate.queryForObject(
            "select count(*) from user_accounts where person_id = ?", Integer.class, person.id());
    return count == null ? 0 : count;
  }

  private int auditCount() {
    Integer count = jdbcTemplate.queryForObject("select count(*) from audit_logs", Integer.class);
    return count == null ? 0 : count;
  }

  private Map<String, Object> lastAuditEntry() {
    return jdbcTemplate.queryForMap(
        "select event_type, actor, person_pseudonym, details from audit_logs"
            + " order by sequence desc limit 1");
  }

  private String auditDetailsProfiles(Map<String, Object> entry) {
    String details = String.valueOf(entry.get("details"));
    JsonNode node = json.readTree(details);
    return node.path("profiles").asString();
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
