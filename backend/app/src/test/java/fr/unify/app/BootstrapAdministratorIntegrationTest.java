package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import fr.unify.identity.application.BootstrapAdministratorCommand;
import fr.unify.identity.application.BootstrapAdministratorResult;
import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import fr.unify.identity.application.BootstrapStatus;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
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
  }

  @AfterAll
  static void closeServers() {
    KEYCLOAK.close();
    OTLP.close();
  }

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private BootstrapFirstAdministratorUseCase useCase;

  @Autowired private AuthorizationPort authorization;

  private final JsonMapper json = JsonMapper.builder().build();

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
    assertThat(KEYCLOAK.createdUserBody()).doesNotContain("password", "credentials");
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
  void createdAdministratorHasPermissionToAccessReservedEndpoints() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(SUBJECT, null, List.of()));
    try {
      assertThatCode(() -> authorization.require(IdentityPermissions.ACCOUNT_READ))
          .doesNotThrowAnyException();
      assertThatCode(() -> authorization.require(PersonPermissions.READ))
          .doesNotThrowAnyException();
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  private int count(String table) {
    Integer count = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
    return count == null ? 0 : count;
  }

  private static BootstrapAdministratorCommand command() {
    return new BootstrapAdministratorCommand(
        "Admin", "Premier", LocalDate.of(1980, 1, 1), EMAIL, "+33 6 00 00 00 00");
  }

  private static final class BootstrapKeycloakStub implements AutoCloseable {

    private final HttpServer server;
    private final String baseUrl;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Map<String, String> usersByEmail = new ConcurrentHashMap<>();
    private final Map<String, List<String>> requiredActionsBySubject = new ConcurrentHashMap<>();
    private final AtomicInteger createUserCount = new AtomicInteger();
    private final AtomicInteger activationRequestCount = new AtomicInteger();
    private volatile String createdUserBody = "";
    private volatile String activationActionsBody = "";

    BootstrapKeycloakStub() {
      try {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      } catch (IOException exception) {
        throw new IllegalStateException("Impossible de démarrer le stub Keycloak", exception);
      }
      baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
      server.createContext("/", this::handle);
      server.start();
    }

    String baseUrl() {
      return baseUrl;
    }

    int createUserCount() {
      return createUserCount.get();
    }

    int activationRequestCount() {
      return activationRequestCount.get();
    }

    String createdUserBody() {
      return createdUserBody;
    }

    String activationActionsBody() {
      return activationActionsBody;
    }

    List<String> userRequiredActions(String subject) {
      return requiredActionsBySubject.getOrDefault(subject, List.of());
    }

    private void handle(HttpExchange exchange) throws IOException {
      String method = exchange.getRequestMethod();
      String path = exchange.getRequestURI().getPath();
      String query = exchange.getRequestURI().getRawQuery();
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

      if (method.equals("POST") && path.equals("/realms/unify/protocol/openid-connect/token")) {
        respond(exchange, 200, "{\"access_token\":\"admin-token\",\"expires_in\":300}");
      } else if (method.equals("GET") && path.equals("/admin/realms/unify/users")) {
        String email = queryParameter(query, "email");
        String id = email == null ? null : usersByEmail.get(email);
        respond(
            exchange,
            200,
            id == null ? "[]" : "[{\"id\":\"" + id + "\",\"email\":\"" + email + "\"}]");
      } else if (method.equals("POST") && path.equals("/admin/realms/unify/users")) {
        createUserCount.incrementAndGet();
        createdUserBody = body;
        JsonNode payload = json.readTree(body);
        String email = payload.path("email").asString();
        usersByEmail.put(email, SUBJECT);
        requiredActionsBySubject.put(
            SUBJECT,
            java.util.stream.StreamSupport.stream(
                    payload.path("requiredActions").spliterator(), false)
                .map(JsonNode::asString)
                .toList());
        exchange
            .getResponseHeaders()
            .add("Location", baseUrl + "/admin/realms/unify/users/" + SUBJECT);
        respond(exchange, 201, "");
      } else if (method.equals("GET") && path.endsWith("/credentials")) {
        respond(exchange, 200, "[]");
      } else if (method.equals("GET") && path.startsWith("/admin/realms/unify/users/")) {
        String id = path.substring(path.lastIndexOf('/') + 1);
        List<String> actions = requiredActionsBySubject.getOrDefault(id, List.of());
        String actionsJson =
            actions.stream()
                .map(action -> "\"" + action + "\"")
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
        respond(
            exchange,
            200,
            "{\"id\":\"" + id + "\",\"enabled\":true,\"requiredActions\":" + actionsJson + "}");
      } else if (method.equals("PUT") && path.endsWith("/execute-actions-email")) {
        activationRequestCount.incrementAndGet();
        activationActionsBody = body;
        respond(exchange, 204, "");
      } else if (method.equals("PUT") && path.startsWith("/admin/realms/unify/users/")) {
        String id = path.substring(path.lastIndexOf('/') + 1);
        JsonNode payload = json.readTree(body);
        List<String> actions =
            payload.has("requiredActions")
                ? java.util.stream.StreamSupport.stream(
                        payload.path("requiredActions").spliterator(), false)
                    .map(JsonNode::asString)
                    .toList()
                : List.copyOf(requiredActionsBySubject.getOrDefault(id, List.of()));
        requiredActionsBySubject.put(id, actions);
        respond(exchange, 204, "");
      } else if (method.equals("POST") && path.endsWith("/logout")) {
        respond(exchange, 204, "");
      } else {
        respond(exchange, 404, "");
      }
    }

    private static String queryParameter(String query, String name) {
      if (query == null) {
        return null;
      }
      for (String pair : query.split("&")) {
        String[] parts = pair.split("=", 2);
        if (URLDecoder.decode(parts[0], StandardCharsets.UTF_8).equals(name)) {
          return parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "";
        }
      }
      return null;
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
      byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
      if (bytes.length > 0) {
        exchange.getResponseBody().write(bytes);
      }
      exchange.close();
    }

    @Override
    public void close() {
      server.stop(0);
    }
  }
}
