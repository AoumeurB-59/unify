package fr.unify.identity.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import fr.unify.identity.application.IdentityProviderPort;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KeycloakAdminAdapterTest {

  private static final String REALM = "unify";
  private static final String SUBJECT = "8b3f9a84-3f4e-4b4f-9a2c-6f0e8e2d1a11";

  private StubKeycloakAdminServer keycloak;
  private IdentityProviderPort identityProvider;

  @BeforeEach
  void setUp() {
    keycloak = new StubKeycloakAdminServer();
    KeycloakAdminProperties properties =
        new KeycloakAdminProperties(keycloak.baseUrl(), REALM, "unify-backend", "backend-secret");
    identityProvider = new KeycloakAdminAdapter(properties);
  }

  @AfterEach
  void tearDown() {
    keycloak.close();
  }

  @Test
  void revokesAllSessionsOfUserThroughAdminApi() {
    identityProvider.revokeSessions(SUBJECT);

    assertThat(keycloak.requests())
        .anySatisfy(request -> {
          assertThat(request.method()).isEqualTo("POST");
          assertThat(request.path()).isEqualTo("/admin/realms/unify/users/" + SUBJECT + "/logout");
          assertThat(request.authorization()).isEqualTo("Bearer admin-token");
        });
  }

  @Test
  void obtainsAdminTokenWithClientCredentials() {
    identityProvider.revokeSessions(SUBJECT);

    assertThat(keycloak.requests())
        .anySatisfy(request -> {
          assertThat(request.method()).isEqualTo("POST");
          assertThat(request.path()).isEqualTo("/realms/unify/protocol/openid-connect/token");
          Map<String, String> form = parseForm(request.body());
          assertThat(form)
              .containsEntry("grant_type", "client_credentials")
              .containsEntry("client_id", "unify-backend")
              .containsEntry("client_secret", "backend-secret");
        });
  }

  @Test
  void requiresTotpEnrollmentWithoutRemovingExistingRequiredActions() {
    keycloak.userRequiredActions(List.of("UPDATE_PASSWORD"));

    identityProvider.requireMfa(SUBJECT);

    Request put =
        keycloak.requests().stream()
            .filter(request -> request.method().equals("PUT"))
            .findFirst()
            .orElseThrow();
    assertThat(put.path()).isEqualTo("/admin/realms/unify/users/" + SUBJECT);
    assertThat(put.authorization()).isEqualTo("Bearer admin-token");
    assertThat(put.body()).contains("\"UPDATE_PASSWORD\"").contains("\"CONFIGURE_TOTP\"");
  }

  @Test
  void doesNotRewriteUserWhenTotpIsAlreadyRequired() {
    keycloak.userRequiredActions(List.of("CONFIGURE_TOTP"));

    identityProvider.requireMfa(SUBJECT);

    assertThat(keycloak.requests())
        .noneMatch(request ->
            request.method().equals("PUT")
                && request.path().equals("/admin/realms/unify/users/" + SUBJECT));
  }

  @Test
  void doesNotRequireTotpWhenUserAlreadyHasOtpCredential() {
    keycloak.userCredentials(List.of("otp"));

    identityProvider.requireMfa(SUBJECT);

    assertThat(keycloak.requests())
        .noneMatch(request ->
            !request.path().endsWith("/credentials")
                && request.path().contains("/admin/realms/unify/users/"));
  }

  @Test
  void failsClearlyWhenAdminTokenIsMissingFromResponse() {
    keycloak.tokenResponse("{}");

    assertThatThrownBy(() -> identityProvider.revokeSessions(SUBJECT))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Jeton");
  }

  @Test
  void failsClearlyWhenUserIsNotFound() {
    keycloak.userResponse("null");

    assertThatThrownBy(() -> identityProvider.requireMfa(SUBJECT))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("introuvable");
  }

  @Test
  void addsTotpWhenRequiredActionsAreAbsentFromUser() {
    keycloak.userResponse("{\"id\":\"" + SUBJECT + "\",\"username\":\"utilisateur@example.test\"}");

    identityProvider.requireMfa(SUBJECT);

    Request put =
        keycloak.requests().stream()
            .filter(request -> request.method().equals("PUT"))
            .findFirst()
            .orElseThrow();
    assertThat(put.body()).contains("\"CONFIGURE_TOTP\"");
  }

  @Test
  void supportsAdminUrlWithTrailingSlash() {
    IdentityProviderPort withTrailingSlash =
        new KeycloakAdminAdapter(
            new KeycloakAdminProperties(
                keycloak.baseUrl() + "/", REALM, "unify-backend", "backend-secret"));

    withTrailingSlash.revokeSessions(SUBJECT);

    assertThat(keycloak.requests())
        .anySatisfy(request -> {
          assertThat(request.method()).isEqualTo("POST");
          assertThat(request.path()).isEqualTo("/realms/unify/protocol/openid-connect/token");
        });
  }

  private static Map<String, String> parseForm(String body) {
    return java.util.Arrays.stream(body.split("&"))
        .map(pair -> pair.split("=", 2))
        .collect(
            java.util.stream.Collectors.toMap(
                parts -> URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                parts ->
                    parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : ""));
  }

  record Request(String method, String path, String authorization, String body) {}

  private static final class StubKeycloakAdminServer implements AutoCloseable {

    private final HttpServer server;
    private final String baseUrl;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private volatile List<String> requiredActions = List.of();
    private volatile List<String> credentialTypes = List.of();
    private volatile String tokenResponse =
        "{\"access_token\":\"admin-token\",\"expires_in\":300,\"token_type\":\"Bearer\"}";
    private volatile String userResponse;

    StubKeycloakAdminServer() {
      try {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      } catch (IOException exception) {
        throw new IllegalStateException(
            "Impossible de démarrer le serveur Keycloak de test", exception);
      }
      baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
      server.createContext("/", this::handle);
      server.start();
    }

    String baseUrl() {
      return baseUrl;
    }

    List<Request> requests() {
      return List.copyOf(requests);
    }

    void userRequiredActions(List<String> actions) {
      requiredActions = actions;
    }

    void userCredentials(List<String> types) {
      credentialTypes = types;
    }

    void tokenResponse(String response) {
      tokenResponse = response;
    }

    void userResponse(String response) {
      userResponse = response;
    }

    private void handle(HttpExchange exchange) throws IOException {
      String method = exchange.getRequestMethod();
      String path = exchange.getRequestURI().getPath();
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      String authorization = exchange.getRequestHeaders().getFirst("Authorization");
      requests.add(new Request(method, path, authorization, body));

      if (path.equals("/realms/unify/protocol/openid-connect/token") && method.equals("POST")) {
        respond(exchange, 200, tokenResponse);
      } else if (method.equals("GET") && path.endsWith("/credentials")) {
        String credentials =
            credentialTypes.stream()
                .map(type -> "{\"type\":\"" + type + "\"}")
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
        respond(exchange, 200, credentials);
      } else if (method.equals("GET") && path.startsWith("/admin/realms/unify/users/")) {
        if (userResponse != null) {
          respond(exchange, 200, userResponse);
        } else {
          respond(
              exchange,
              200,
              "{\"id\":\""
                  + SUBJECT
                  + "\",\"username\":\"utilisateur@example.test\",\"enabled\":true,"
                  + "\"requiredActions\":"
                  + toJsonArray(requiredActions)
                  + "}");
        }
      } else if (method.equals("PUT") && path.startsWith("/admin/realms/unify/users/")) {
        respond(exchange, 204, "");
      } else if (method.equals("POST") && path.endsWith("/logout")) {
        respond(exchange, 204, "");
      } else {
        respond(exchange, 404, "");
      }
    }

    private static String toJsonArray(List<String> values) {
      return values.stream()
          .map(value -> "\"" + value + "\"")
          .collect(java.util.stream.Collectors.joining(",", "[", "]"));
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
