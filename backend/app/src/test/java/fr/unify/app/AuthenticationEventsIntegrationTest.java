package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.keycloak.spi.UnifyAuthEventsListenerProviderFactory;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.events.Event;
import org.keycloak.events.EventListenerProvider;
import org.keycloak.events.EventType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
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
class AuthenticationEventsIntegrationTest {

  private static final String PSEUDONYM_KEY = "change-me-local-dev";
  private static final String SERVICE_SECRET = "auth-events-test-secret";
  private static final String APP_USER = "unify_app";
  private static final String APP_PASSWORD = "unify-app-test-password";
  private static final TestIdentityServer IDENTITY = new TestIdentityServer();
  private static final BootstrapKeycloakStub KEYCLOAK = new BootstrapKeycloakStub();
  private static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  @Container
  static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:17-alpine")
          .withInitScript("db/test/01-create-app-role.sql");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", () -> APP_USER);
    registry.add("spring.datasource.password", () -> APP_PASSWORD);
    registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
    registry.add("spring.flyway.user", POSTGRES::getUsername);
    registry.add("spring.flyway.password", POSTGRES::getPassword);
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", IDENTITY::issuer);
    registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", IDENTITY::jwkSetUri);
    registry.add("unify.identity.keycloak.admin-url", KEYCLOAK::baseUrl);
    registry.add("unify.identity.keycloak.client-secret", () -> "backend-secret");
    registry.add("unify.audit.pseudonym-key", () -> PSEUDONYM_KEY);
    registry.add("unify.auth-events.secret", () -> SERVICE_SECRET);
  }

  @AfterAll
  static void closeServers() {
    OTLP.close();
    IDENTITY.close();
    KEYCLOAK.close();
  }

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
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    jdbcTemplate.update("delete from user_account_profiles");
    jdbcTemplate.update("delete from user_accounts");
    jdbcTemplate.update("delete from persons");
  }

  @Test
  void recordsAuthenticationEventSentBySpiInAuditLog() throws Exception {
    Person alice = saveAlice();
    Instant occurredAt = Instant.parse("2026-12-22T10:15:30.123Z");
    String previousEndpoint = System.getProperty("UNIFY_AUTH_EVENTS_ENDPOINT");
    String previousSecret = System.getProperty("UNIFY_AUTH_EVENTS_SECRET");
    System.setProperty(
        "UNIFY_AUTH_EVENTS_ENDPOINT", "http://localhost:" + port + "/api/v1/internal/auth-events");
    System.setProperty("UNIFY_AUTH_EVENTS_SECRET", SERVICE_SECRET);
    UnifyAuthEventsListenerProviderFactory factory = new UnifyAuthEventsListenerProviderFactory();
    factory.init(null);
    EventListenerProvider provider = factory.create(null);
    try {
      Event event = new Event();
      event.setId("evt-alice-login");
      event.setType(EventType.LOGIN);
      event.setTime(occurredAt.toEpochMilli());
      event.setUserId("subject-alice");
      event.setClientId("unify-web");
      event.setIpAddress("192.0.2.30");
      event.setDetails(Map.of("auth_method", "openid-connect"));

      provider.onEvent(event);

      AuditEntry entry = awaitEntryForEvent("evt-alice-login");
      assertThat(entry.actor()).isEqualTo("keycloak");
      assertThat(entry.eventType()).isEqualTo(AuditEventType.LOGIN_SUCCEEDED);
      assertThat(entry.personPseudonym()).isEqualTo(expectedPseudonym(alice.id()));
      assertThat(entry.occurredAt()).isEqualTo(occurredAt);
      assertThat(entry.details())
          .containsEntry("clientId", "unify-web")
          .containsEntry("ipAddress", "192.0.2.30")
          .containsEntry("authMethod", "openid-connect");
      assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
    } finally {
      provider.close();
      factory.close();
      restoreProperty("UNIFY_AUTH_EVENTS_ENDPOINT", previousEndpoint);
      restoreProperty("UNIFY_AUTH_EVENTS_SECRET", previousSecret);
    }
  }

  @Test
  void writesAllRetainedAuthenticationEventTypesToAuditLog() throws Exception {
    saveAlice();
    Map<String, String> events =
        Map.of(
            "evt-login", "LOGIN_SUCCEEDED",
            "evt-login-error", "LOGIN_FAILED",
            "evt-mfa-on", "MFA_ENABLED",
            "evt-mfa-off", "MFA_DISABLED",
            "evt-recovery", "RECOVERY_CODE_USED",
            "evt-password", "PASSWORD_RESET");

    for (Map.Entry<String, String> event : events.entrySet()) {
      postEvent(
              SERVICE_SECRET,
              authenticationEvent(
                  event.getKey(), event.getValue(), "subject-alice", Instant.now(), Map.of()))
          .expectStatus()
          .isAccepted();
    }

    List<AuditEventType> types =
        events.keySet().stream().map(this::entryForEvent).map(AuditEntry::eventType).toList();
    assertThat(types)
        .containsExactlyInAnyOrder(
            AuditEventType.LOGIN_SUCCEEDED,
            AuditEventType.LOGIN_FAILED,
            AuditEventType.MFA_ENABLED,
            AuditEventType.MFA_DISABLED,
            AuditEventType.RECOVERY_CODE_USED,
            AuditEventType.PASSWORD_RESET);
  }

  @Test
  void refusesInternalEndpointWithoutValidServiceSecret() throws Exception {
    long before = maxSequence();
    String payload =
        authenticationEvent(
            "evt-refused", "LOGIN_SUCCEEDED", "subject-alice", Instant.now(), Map.of());

    client
        .post()
        .uri("/api/v1/internal/auth-events")
        .contentType(MediaType.APPLICATION_JSON)
        .body(payload)
        .exchange()
        .expectStatus()
        .isUnauthorized();

    client
        .post()
        .uri("/api/v1/internal/auth-events")
        .header("X-Unify-Service-Secret", "mauvais-secret")
        .contentType(MediaType.APPLICATION_JSON)
        .body(payload)
        .exchange()
        .expectStatus()
        .isUnauthorized();

    client
        .post()
        .uri("/api/v1/internal/auth-events")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-alice"))
        .contentType(MediaType.APPLICATION_JSON)
        .body(payload)
        .exchange()
        .expectStatus()
        .isUnauthorized();

    assertThat(maxSequence()).isEqualTo(before);
  }

  @Test
  void authenticatedUserListsOnlyOwnLoginHistory() throws Exception {
    saveAlice();
    saveBob();
    Instant aliceLoginAt = Instant.parse("2026-12-22T11:00:00Z");
    postEvent(
            SERVICE_SECRET,
            authenticationEvent(
                "evt-alice-1", "LOGIN_SUCCEEDED", "subject-alice", aliceLoginAt, Map.of()))
        .expectStatus()
        .isAccepted();
    postEvent(
            SERVICE_SECRET,
            authenticationEvent(
                "evt-alice-2",
                "LOGIN_FAILED",
                "subject-alice",
                aliceLoginAt.plusSeconds(5),
                Map.of("error", "INVALID_USER_CREDENTIALS")))
        .expectStatus()
        .isAccepted();
    postEvent(
            SERVICE_SECRET,
            authenticationEvent(
                "evt-bob-1",
                "LOGIN_SUCCEEDED",
                "subject-bob",
                aliceLoginAt.plusSeconds(10),
                Map.of()))
        .expectStatus()
        .isAccepted();

    JsonNode aliceHistory = listHistory("subject-alice");
    assertThat(aliceHistory.path("totalElements").asLong()).isEqualTo(2);
    assertThat(aliceHistory.path("items").toString())
        .contains("LOGIN_SUCCEEDED", "LOGIN_FAILED", "evt-alice-1", "evt-alice-2")
        .doesNotContain("subject-bob", "evt-bob-1");
    assertThat(aliceHistory.path("items").get(0).path("eventType").asString())
        .isEqualTo("LOGIN_FAILED");
    assertThat(aliceHistory.path("items").get(1).path("occurredAt").asString())
        .isEqualTo(aliceLoginAt.toString());

    JsonNode bobHistory = listHistory("subject-bob");
    assertThat(bobHistory.path("totalElements").asLong()).isEqualTo(1);
    assertThat(bobHistory.path("items").toString())
        .contains("evt-bob-1")
        .doesNotContain("evt-alice-1", "evt-alice-2");
  }

  @Test
  void loginHistoryRequiresAuthenticationAndValidatesPagination() {
    client.get().uri("/api/v1/me/login-history").exchange().expectStatus().isUnauthorized();

    EntityExchangeResult<String> invalid =
        client
            .get()
            .uri("/api/v1/me/login-history?page=-1&size=101")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-sans-compte"))
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(json.readTree(invalid.getResponseBody()).path("code").asString())
        .isEqualTo("VALIDATION_ERROR");
  }

  @Test
  void rejectsUnsupportedEventTypeOnInternalEndpoint() throws Exception {
    String payload =
        authenticationEvent(
            "evt-invalid", "ACCESS_DENIED", "subject-alice", Instant.now(), Map.of());

    postEvent(SERVICE_SECRET, payload).expectStatus().isBadRequest();
  }

  private Person saveAlice() {
    Person person =
        personRepository.save(
            Person.create(
                "Dupont", "Alice", LocalDate.of(1990, 1, 1), "alice.audit@example.test", null));
    userAccountRepository.save(
        UserAccount.create(person.id(), "subject-alice", Set.of(Profile.INTERVENANT))
            .acceptInvitation());
    return person;
  }

  private Person saveBob() {
    Person person =
        personRepository.save(
            Person.create(
                "Martin", "Bob", LocalDate.of(1991, 2, 2), "bob.audit@example.test", null));
    userAccountRepository.save(
        UserAccount.create(person.id(), "subject-bob", Set.of()).acceptInvitation());
    return person;
  }

  private RestTestClient.ResponseSpec postEvent(String secret, String payload) {
    RestTestClient.RequestBodySpec request =
        secret == null
            ? client.post().uri("/api/v1/internal/auth-events")
            : client
                .post()
                .uri("/api/v1/internal/auth-events")
                .header("X-Unify-Service-Secret", secret);
    return request.contentType(MediaType.APPLICATION_JSON).body(payload).exchange();
  }

  private JsonNode listHistory(String subject) throws Exception {
    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/me/login-history?page=0&size=20")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(subject))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    return json.readTree(response.getResponseBody());
  }

  private String authenticationEvent(
      String eventId,
      String eventType,
      String subject,
      Instant occurredAt,
      Map<String, String> details) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("eventId", eventId);
    payload.put("eventType", eventType);
    payload.put("subject", subject);
    payload.put("occurredAt", occurredAt.toString());
    payload.put("details", details);
    return json.writeValueAsString(payload);
  }

  private AuditEntry entryForEvent(String eventId) {
    return auditLogRepository.findAllOrderedBySequence().stream()
        .filter(entry -> eventId.equals(entry.details().get("eventId")))
        .findFirst()
        .orElseThrow(() -> new AssertionError("Entrée d'audit introuvable pour " + eventId));
  }

  private AuditEntry awaitEntryForEvent(String eventId) throws InterruptedException {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < deadline) {
      Optional<AuditEntry> found =
          auditLogRepository.findAllOrderedBySequence().stream()
              .filter(entry -> eventId.equals(entry.details().get("eventId")))
              .findFirst();
      if (found.isPresent()) {
        return found.get();
      }
      Thread.sleep(50);
    }
    throw new AssertionError("Entrée d'audit non reçue depuis le SPI pour " + eventId);
  }

  private static void restoreProperty(String name, String previous) {
    if (previous == null) {
      System.clearProperty(name);
    } else {
      System.setProperty(name, previous);
    }
  }

  private long maxSequence() {
    return auditLogRepository.findLast().map(AuditEntry::sequence).orElse(0L);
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
