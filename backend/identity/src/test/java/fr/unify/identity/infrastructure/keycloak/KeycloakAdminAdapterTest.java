package fr.unify.identity.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import fr.unify.identity.application.IdentityProviderException;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KeycloakAdminAdapterTest {

  private static final String REALM = "unify";
  private static final String SUBJECT = "8b3f9a84-3f4e-4b4f-9a2c-6f0e8e2d1a11";

  private StubKeycloakAdminServer keycloak;
  private IdentityProviderPort identityProvider;
  private final JsonMapper json = JsonMapper.builder().build();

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
  void disablesUserInKeycloakAndRevokesActiveSessions() {
    identityProvider.disableUser(SUBJECT);

    Request put =
        keycloak.requests().stream()
            .filter(request -> request.method().equals("PUT"))
            .findFirst()
            .orElseThrow();
    assertThat(put.path()).isEqualTo("/admin/realms/unify/users/" + SUBJECT);
    assertThat(put.authorization()).isEqualTo("Bearer admin-token");
    JsonNode body = json.readTree(put.body());
    assertThat(body.path("enabled").asBoolean()).isFalse();
    assertThat(body.path("username").asString()).isEqualTo("utilisateur@example.test");
    assertThat(keycloak.requests())
        .anySatisfy(request -> {
          assertThat(request.method()).isEqualTo("POST");
          assertThat(request.path()).isEqualTo("/admin/realms/unify/users/" + SUBJECT + "/logout");
        });
  }

  @Test
  void enablesUserInKeycloakWithoutRevokingSessions() {
    identityProvider.enableUser(SUBJECT);

    Request put =
        keycloak.requests().stream()
            .filter(request -> request.method().equals("PUT"))
            .findFirst()
            .orElseThrow();
    assertThat(put.path()).isEqualTo("/admin/realms/unify/users/" + SUBJECT);
    assertThat(json.readTree(put.body()).path("enabled").asBoolean()).isTrue();
    assertThat(keycloak.requests()).noneMatch(request -> request.path().endsWith("/logout"));
  }

  @Test
  void deletesUserThroughAdminApi() {
    identityProvider.deleteUser(SUBJECT);

    assertThat(keycloak.requests())
        .anySatisfy(request -> {
          assertThat(request.method()).isEqualTo("DELETE");
          assertThat(request.path()).isEqualTo("/admin/realms/unify/users/" + SUBJECT);
          assertThat(request.authorization()).isEqualTo("Bearer admin-token");
        });
  }

  @Test
  void treatsAlreadyAbsentUserAsDeleted() {
    keycloak.deleteStatus(404);

    assertThatCode(() -> identityProvider.deleteUser(SUBJECT)).doesNotThrowAnyException();
  }

  @Test
  void wrapsDeleteErrorsInIdentityProviderException() {
    keycloak.failWithStatus(500);

    assertThatThrownBy(() -> identityProvider.deleteUser(SUBJECT))
        .isInstanceOf(IdentityProviderException.class)
        .hasMessageContaining("500");
  }

  @Test
  void failsClearlyWhenDisablingAnUnknownUser() {
    keycloak.userResponse("null");

    assertThatThrownBy(() -> identityProvider.disableUser(SUBJECT))
        .isInstanceOf(IdentityProviderException.class)
        .hasMessageContaining("introuvable");
  }

  @Test
  void anonymizesUserIdentityInKeycloak() {
    identityProvider.anonymizeUser(
        SUBJECT, new IdentityProviderUser("anonyme-1@anonyme.invalid", "Anonymisé", "Anonymisé"));

    Request put =
        keycloak.requests().stream()
            .filter(request -> request.method().equals("PUT"))
            .findFirst()
            .orElseThrow();
    assertThat(put.path()).isEqualTo("/admin/realms/unify/users/" + SUBJECT);
    assertThat(put.authorization()).isEqualTo("Bearer admin-token");
    JsonNode body = json.readTree(put.body());
    assertThat(body.path("username").asString()).isEqualTo("anonyme-1@anonyme.invalid");
    assertThat(body.path("email").asString()).isEqualTo("anonyme-1@anonyme.invalid");
    assertThat(body.path("firstName").asString()).isEqualTo("Anonymisé");
    assertThat(body.path("lastName").asString()).isEqualTo("Anonymisé");
  }

  @Test
  void leavesAlreadyAbsentKeycloakUserWithoutEffectOnAnonymization() {
    keycloak.userResponse("null");

    assertThatCode(() ->
            identityProvider.anonymizeUser(
                SUBJECT,
                new IdentityProviderUser("anonyme-1@anonyme.invalid", "Anonymisé", "Anonymisé")))
        .doesNotThrowAnyException();
    assertThat(keycloak.requests()).noneMatch(request -> request.method().equals("PUT"));
  }

  @Test
  void treatsMissingKeycloakUserOnAnonymizationAsAlreadyErased() {
    keycloak.failWithStatus(404);

    assertThatCode(() ->
            identityProvider.anonymizeUser(
                SUBJECT,
                new IdentityProviderUser("anonyme-1@anonyme.invalid", "Anonymisé", "Anonymisé")))
        .doesNotThrowAnyException();
  }

  @Test
  void wrapsAnonymizationErrorsInIdentityProviderException() {
    keycloak.failWithStatus(500);

    assertThatThrownBy(() ->
            identityProvider.anonymizeUser(
                SUBJECT,
                new IdentityProviderUser("anonyme-1@anonyme.invalid", "Anonymisé", "Anonymisé")))
        .isInstanceOf(IdentityProviderException.class)
        .hasMessageContaining("500");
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

  @Test
  void findsUserByExactEmail() {
    keycloak.addDirectoryUser(SUBJECT, "admin.premier@example.test");

    assertThat(identityProvider.findUserByEmail("admin.premier@example.test")).contains(SUBJECT);
    assertThat(identityProvider.findUserByEmail("inconnu@example.test")).isEmpty();

    Request lookup =
        keycloak.requests().stream()
            .filter(request -> request.method().equals("GET"))
            .filter(request -> request.path().equals("/admin/realms/unify/users"))
            .findFirst()
            .orElseThrow();
    String decodedQuery = URLDecoder.decode(lookup.query(), StandardCharsets.UTF_8);
    assertThat(decodedQuery).contains("email=admin.premier@example.test").contains("exact=true");
    assertThat(lookup.authorization()).isEqualTo("Bearer admin-token");
  }

  @Test
  void createsUserWithRequiredActionsAndNoPasswordThroughAdminApi() {
    String subject =
        identityProvider.createUser(
            new IdentityProviderUser("admin.premier@example.test", "Premier", "Admin"));

    assertThat(subject).isEqualTo(SUBJECT);
    Request post =
        keycloak.requests().stream()
            .filter(request -> request.method().equals("POST"))
            .filter(request -> request.path().equals("/admin/realms/unify/users"))
            .findFirst()
            .orElseThrow();
    assertThat(post.authorization()).isEqualTo("Bearer admin-token");
    JsonNode body = json.readTree(post.body());
    assertThat(body.path("username").asString()).isEqualTo("admin.premier@example.test");
    assertThat(body.path("email").asString()).isEqualTo("admin.premier@example.test");
    assertThat(body.path("firstName").asString()).isEqualTo("Premier");
    assertThat(body.path("lastName").asString()).isEqualTo("Admin");
    assertThat(body.path("enabled").asBoolean()).isTrue();
    assertThat(body.path("emailVerified").asBoolean()).isFalse();
    assertThat(body.path("requiredActions").toString()).contains("UPDATE_PASSWORD", "VERIFY_EMAIL");
    assertThat(body.has("credentials")).isFalse();
    assertThat(body.has("password")).isFalse();
  }

  @Test
  void failsClearlyWhenServiceAccountCredentialsAreMissing() {
    IdentityProviderPort withoutSecret =
        new KeycloakAdminAdapter(
            new KeycloakAdminProperties(keycloak.baseUrl(), REALM, "unify-backend", " "));

    assertThatThrownBy(() -> withoutSecret.findUserByEmail("admin@example.test"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("KEYCLOAK_ADMIN_CLIENT_SECRET");
    assertThat(keycloak.requests()).isEmpty();
  }

  @Test
  void fallsBackToEmailLookupWhenCreateLocationHeaderIsMissing() {
    keycloak.omitLocationHeader(true);
    keycloak.addDirectoryUser(SUBJECT, "admin.premier@example.test");

    assertThat(
            identityProvider.createUser(
                new IdentityProviderUser("admin.premier@example.test", "Premier", "Admin")))
        .isEqualTo(SUBJECT);
  }

  @Test
  void failsClearlyWhenCreatedUserCannotBeResolved() {
    keycloak.omitLocationHeader(true);

    assertThatThrownBy(() ->
            identityProvider.createUser(
                new IdentityProviderUser("admin.premier@example.test", "Premier", "Admin")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Keycloak");
  }

  @Test
  void sendsOneTimeActivationEmailRequestingPasswordUpdateAndEmailVerification() {
    identityProvider.sendActivationEmail(SUBJECT);

    Request put =
        keycloak.requests().stream()
            .filter(request -> request.method().equals("PUT"))
            .findFirst()
            .orElseThrow();
    assertThat(put.path())
        .isEqualTo("/admin/realms/unify/users/" + SUBJECT + "/execute-actions-email");
    assertThat(put.authorization()).isEqualTo("Bearer admin-token");
    JsonNode actions = json.readTree(put.body());
    assertThat(actions.toString()).contains("UPDATE_PASSWORD", "VERIFY_EMAIL");
  }

  @Test
  void wrapsKeycloakHttpErrorsInExplicitIdentityProviderException() {
    keycloak.failWithStatus(500);

    assertThatThrownBy(() -> identityProvider.sendActivationEmail(SUBJECT))
        .isInstanceOf(IdentityProviderException.class)
        .hasMessageContaining("500");
  }

  @Test
  void updatesLoginEmailAndUsernameAndMarksEmailVerifiedPreservingOtherAttributes() {
    keycloak.userResponse(
        "{\"id\":\""
            + SUBJECT
            + "\",\"username\":\"ancienne@example.test\",\"email\":\"ancienne@example.test\","
            + "\"firstName\":\"Marie\",\"lastName\":\"Dupont\",\"enabled\":false,"
            + "\"emailVerified\":false,\"requiredActions\":[\"UPDATE_PASSWORD\"]}");

    identityProvider.updateLoginEmail(SUBJECT, "nouvelle@example.test");

    Request put =
        keycloak.requests().stream()
            .filter(request -> request.method().equals("PUT"))
            .filter(request -> request.path().equals("/admin/realms/unify/users/" + SUBJECT))
            .findFirst()
            .orElseThrow();
    assertThat(put.authorization()).isEqualTo("Bearer admin-token");
    JsonNode body = json.readTree(put.body());
    assertThat(body.path("username").asString()).isEqualTo("nouvelle@example.test");
    assertThat(body.path("email").asString()).isEqualTo("nouvelle@example.test");
    assertThat(body.path("emailVerified").asBoolean()).isTrue();
    assertThat(body.path("enabled").asBoolean()).isFalse();
    assertThat(body.path("firstName").asString()).isEqualTo("Marie");
    assertThat(body.path("lastName").asString()).isEqualTo("Dupont");
    assertThat(body.path("requiredActions").toString()).contains("UPDATE_PASSWORD");
  }

  @Test
  void failsClearlyWhenUpdatingLoginEmailOfUnknownUser() {
    keycloak.userResponse("null");

    assertThatThrownBy(() -> identityProvider.updateLoginEmail(SUBJECT, "nouvelle@example.test"))
        .isInstanceOf(IdentityProviderException.class)
        .hasMessageContaining("introuvable");
  }

  @Test
  void wrapsKeycloakErrorsWhenUpdatingLoginEmail() {
    keycloak.failWithStatus(503);

    assertThatThrownBy(() -> identityProvider.updateLoginEmail(SUBJECT, "nouvelle@example.test"))
        .isInstanceOf(IdentityProviderException.class)
        .hasMessageContaining("503");
  }

  @Test
  void wrapsUnreachableKeycloakInExplicitIdentityProviderException() {
    String baseUrl = keycloak.baseUrl();
    keycloak.close();
    IdentityProviderPort unreachable =
        new KeycloakAdminAdapter(
            new KeycloakAdminProperties(baseUrl, REALM, "unify-backend", "backend-secret"));

    assertThatThrownBy(() -> unreachable.sendActivationEmail(SUBJECT))
        .isInstanceOf(IdentityProviderException.class)
        .hasMessageContaining("Keycloak");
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

  record Request(String method, String path, String query, String authorization, String body) {}

  private static final class StubKeycloakAdminServer implements AutoCloseable {

    private final HttpServer server;
    private final String baseUrl;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private final Map<String, String> directoryUsersByEmail = new LinkedHashMap<>();
    private volatile List<String> requiredActions = List.of();
    private volatile List<String> credentialTypes = List.of();
    private volatile String tokenResponse =
        "{\"access_token\":\"admin-token\",\"expires_in\":300,\"token_type\":\"Bearer\"}";
    private volatile String userResponse;
    private volatile boolean omitLocationHeader;
    private volatile int failureStatus;
    private volatile int deleteStatus = 204;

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

    void addDirectoryUser(String id, String email) {
      directoryUsersByEmail.put(email, id);
    }

    void omitLocationHeader(boolean omit) {
      omitLocationHeader = omit;
    }

    void failWithStatus(int status) {
      failureStatus = status;
    }

    void deleteStatus(int status) {
      deleteStatus = status;
    }

    private void handle(HttpExchange exchange) throws IOException {
      String method = exchange.getRequestMethod();
      String path = exchange.getRequestURI().getPath();
      String query = exchange.getRequestURI().getRawQuery();
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      String authorization = exchange.getRequestHeaders().getFirst("Authorization");
      requests.add(new Request(method, path, query, authorization, body));

      if (failureStatus > 0 && !path.equals("/realms/unify/protocol/openid-connect/token")) {
        respond(exchange, failureStatus, "{\"error\":\"unavailable\"}");
        return;
      }
      if (path.equals("/realms/unify/protocol/openid-connect/token") && method.equals("POST")) {
        respond(exchange, 200, tokenResponse);
      } else if (method.equals("GET") && path.endsWith("/credentials")) {
        String credentials =
            credentialTypes.stream()
                .map(type -> "{\"type\":\"" + type + "\"}")
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
        respond(exchange, 200, credentials);
      } else if (method.equals("GET") && path.equals("/admin/realms/unify/users")) {
        String email = queryParameter(query, "email");
        String id = email == null ? null : directoryUsersByEmail.get(email);
        String users = id == null ? "[]" : "[{\"id\":\"" + id + "\",\"email\":\"" + email + "\"}]";
        respond(exchange, 200, users);
      } else if (method.equals("POST") && path.equals("/admin/realms/unify/users")) {
        if (omitLocationHeader) {
          respond(exchange, 201, "");
        } else {
          exchange
              .getResponseHeaders()
              .add("Location", baseUrl + "/admin/realms/unify/users/" + SUBJECT);
          respond(exchange, 201, "");
        }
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
      } else if (method.equals("DELETE") && path.startsWith("/admin/realms/unify/users/")) {
        respond(exchange, deleteStatus, "");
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
        String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
        if (key.equals(name)) {
          return parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "";
        }
      }
      return null;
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
