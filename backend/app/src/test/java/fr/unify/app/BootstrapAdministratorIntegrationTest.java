package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.BootstrapAdministratorCommand;
import fr.unify.identity.application.BootstrapAdministratorResult;
import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import fr.unify.identity.application.BootstrapStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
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

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "unify.bootstrap.enabled=true",
      "unify.bootstrap.email=admin.premier@example.test",
      "unify.bootstrap.last-name=Admin",
      "unify.bootstrap.first-name=Premier",
      "unify.bootstrap.birth-date=1980-01-01",
      "unify.bootstrap.phone=+33 6 00 00 00 00"
    })
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BootstrapAdministratorIntegrationTest {

  private static final String SUBJECT = "bootstrap-admin-subject";
  private static final String EMAIL = "admin.premier@example.test";
  private static final BootstrapKeycloakStub KEYCLOAK = new BootstrapKeycloakStub();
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

  @Autowired private BootstrapFirstAdministratorUseCase useCase;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
  }

  @Test
  void commandCreatesPersonKeycloakUserAndAdministratorAccountWithSelfServiceProfile() {
    Map<String, Object> account =
        jdbcTemplate.queryForMap(
            """
            select a.id, a.person_id, a.subject, a.status, a.invitation_status,
                   p.last_name, p.first_name, p.birth_date, p.email, p.phone
            from user_accounts a
            join persons p on p.id = a.person_id
            """);

    assertThat(account.get("subject")).isEqualTo(SUBJECT);
    assertThat(account.get("status")).isEqualTo("ACTIVE");
    assertThat(account.get("invitation_status")).isEqualTo("PENDING");
    assertThat(account.get("last_name")).isEqualTo("Admin");
    assertThat(account.get("first_name")).isEqualTo("Premier");
    assertThat(account.get("birth_date").toString()).isEqualTo("1980-01-01");
    assertThat(account.get("email")).isEqualTo(EMAIL);
    assertThat(account.get("phone")).isEqualTo("+33 6 00 00 00 00");
    List<String> profiles =
        jdbcTemplate.queryForList(
            "select profile from user_account_profiles where user_account_id = ?",
            String.class,
            account.get("id"));
    assertThat(profiles).containsExactlyInAnyOrder("ADMINISTRATEUR", "ELEVE_ADHERENT");

    assertThat(KEYCLOAK.createUserCount()).isEqualTo(1);
    JsonNode created = json.readTree(KEYCLOAK.createdUserBody());
    assertThat(created.path("username").asString()).isEqualTo(EMAIL);
    assertThat(created.path("email").asString()).isEqualTo(EMAIL);
    assertThat(created.path("requiredActions").toString())
        .contains("UPDATE_PASSWORD", "VERIFY_EMAIL");
    assertThat(created.has("credentials")).isFalse();
    assertThat(created.has("password")).isFalse();
    assertThat(KEYCLOAK.userRequiredActions(SUBJECT)).contains("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(1);
    assertThat(KEYCLOAK.activationActionsBody()).contains("UPDATE_PASSWORD", "VERIFY_EMAIL");
  }

  @Test
  void rerunningCommandDoesNotCreateDuplicatesAndReportsExistingState() {
    BootstrapAdministratorResult result = useCase.bootstrap(command());

    assertThat(result.status()).isEqualTo(BootstrapStatus.ALREADY_INITIALIZED);
    assertThat(result.subject()).isEqualTo(SUBJECT);
    assertThat(count("persons")).isEqualTo(1);
    assertThat(count("user_accounts")).isEqualTo(1);
    assertThat(count("user_account_profiles")).isEqualTo(2);
    assertThat(KEYCLOAK.createUserCount()).isEqualTo(1);
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(1);
  }

  @Test
  void createdAdministratorAccessesReservedEndpointsThroughApi() {
    EntityExchangeResult<String> profile =
        client
            .get()
            .uri("/api/v1/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(SUBJECT))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    JsonNode profileBody = json.readTree(profile.getResponseBody());
    assertThat(profileBody.path("email").asString()).isEqualTo(EMAIL);
    assertThat(profileBody.path("profiles").toString())
        .isEqualTo("[\"ADMINISTRATEUR\",\"ELEVE_ADHERENT\"]");

    client
        .get()
        .uri("/api/v1/persons?page=0&size=20")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor(SUBJECT))
        .exchange()
        .expectStatus()
        .isOk();
    client.get().uri("/api/v1/persons").exchange().expectStatus().isUnauthorized();
  }

  private int count(String table) {
    Integer count = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
    return count == null ? 0 : count;
  }

  private static BootstrapAdministratorCommand command() {
    return new BootstrapAdministratorCommand(
        "Admin", "Premier", LocalDate.of(1980, 1, 1), EMAIL, "+33 6 00 00 00 00");
  }
}
