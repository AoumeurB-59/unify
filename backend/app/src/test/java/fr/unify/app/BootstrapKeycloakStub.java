package fr.unify.app;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Stub HTTP de l'API Admin Keycloak pour les tests d'intégration de l'amorçage. */
final class BootstrapKeycloakStub implements AutoCloseable {

  private static final String SUBJECT = "bootstrap-admin-subject";

  private final HttpServer server;
  private final String baseUrl;
  private final JsonMapper json = JsonMapper.builder().build();
  private final Map<String, String> usersByEmail = new ConcurrentHashMap<>();
  private final Map<String, List<String>> requiredActionsBySubject = new ConcurrentHashMap<>();
  private final AtomicInteger createUserCount = new AtomicInteger();
  private final AtomicInteger activationRequestCount = new AtomicInteger();
  private volatile String createdUserBody = "";
  private volatile String activationActionsBody = "";
  private volatile boolean failActivation;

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

  void failActivation(boolean fail) {
    failActivation = fail;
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
          StreamSupport.stream(payload.path("requiredActions").spliterator(), false)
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
              .collect(Collectors.joining(",", "[", "]"));
      respond(
          exchange,
          200,
          "{\"id\":\"" + id + "\",\"enabled\":true,\"requiredActions\":" + actionsJson + "}");
    } else if (method.equals("PUT") && path.endsWith("/execute-actions-email")) {
      activationRequestCount.incrementAndGet();
      activationActionsBody = body;
      if (failActivation) {
        respond(exchange, 500, "{\"error\":\"smtp unavailable\"}");
      } else {
        respond(exchange, 204, "");
      }
    } else if (method.equals("PUT") && path.startsWith("/admin/realms/unify/users/")) {
      String id = path.substring(path.lastIndexOf('/') + 1);
      JsonNode payload = json.readTree(body);
      List<String> actions =
          payload.has("requiredActions")
              ? StreamSupport.stream(payload.path("requiredActions").spliterator(), false)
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
