package fr.unify.app;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Stub HTTP de l'API Admin Keycloak pour les tests d'intégration des invitations. */
final class InvitationKeycloakStub implements AutoCloseable {

  private final HttpServer server;
  private final String baseUrl;
  private final JsonMapper json = JsonMapper.builder().build();
  private final Map<String, String> subjectByEmail = new ConcurrentHashMap<>();
  private final Map<String, UserState> usersBySubject = new ConcurrentHashMap<>();
  private final List<String> createdUserBodies = new ArrayList<>();
  private final List<String> activationBodies = new ArrayList<>();
  private final List<String> activationSubjects = new ArrayList<>();
  private final List<String> logoutSubjects = new CopyOnWriteArrayList<>();
  private final AtomicInteger createUserCount = new AtomicInteger();
  private final AtomicInteger activationRequestCount = new AtomicInteger();
  private final AtomicInteger subjectSequence = new AtomicInteger();
  private volatile int failAdminStatus;
  private volatile boolean failActivation;

  InvitationKeycloakStub() {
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

  void reset() {
    subjectByEmail.clear();
    usersBySubject.clear();
    synchronized (createdUserBodies) {
      createdUserBodies.clear();
    }
    synchronized (activationBodies) {
      activationBodies.clear();
    }
    activationSubjects.clear();
    logoutSubjects.clear();
    createUserCount.set(0);
    activationRequestCount.set(0);
    subjectSequence.set(0);
    failAdminStatus = 0;
    failActivation = false;
  }

  void failAdminRequests(int status) {
    failAdminStatus = status;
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

  List<String> createdUserBodies() {
    synchronized (createdUserBodies) {
      return List.copyOf(createdUserBodies);
    }
  }

  List<String> activationBodies() {
    synchronized (activationBodies) {
      return List.copyOf(activationBodies);
    }
  }

  List<String> activationSubjects() {
    return List.copyOf(activationSubjects);
  }

  List<String> logoutSubjects() {
    return List.copyOf(logoutSubjects);
  }

  boolean isEnabled(String subject) {
    UserState state = usersBySubject.get(subject);
    return state != null && state.enabled;
  }

  String subjectFor(String email) {
    return subjectByEmail.get(email);
  }

  List<String> requiredActions(String subject) {
    UserState state = usersBySubject.get(subject);
    return state == null ? List.of() : List.copyOf(state.requiredActions);
  }

  private void handle(HttpExchange exchange) throws IOException {
    String method = exchange.getRequestMethod();
    String path = exchange.getRequestURI().getPath();
    String query = exchange.getRequestURI().getRawQuery();
    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

    if (path.equals("/realms/unify/protocol/openid-connect/token") && method.equals("POST")) {
      respond(exchange, 200, "{\"access_token\":\"admin-token\",\"expires_in\":300}");
      return;
    }
    if (failAdminStatus > 0) {
      respond(exchange, failAdminStatus, "{\"error\":\"unavailable\"}");
      return;
    }
    if (path.equals("/admin/realms/unify/users") && method.equals("GET")) {
      handleFindUsers(exchange, query);
    } else if (path.equals("/admin/realms/unify/users") && method.equals("POST")) {
      handleCreateUser(exchange, body);
    } else if (method.equals("GET") && path.endsWith("/credentials")) {
      respond(exchange, 200, "[]");
    } else if (method.equals("GET") && path.startsWith("/admin/realms/unify/users/")) {
      handleGetUser(exchange, subjectOf(path));
    } else if (method.equals("PUT") && path.endsWith("/execute-actions-email")) {
      handleExecuteActionsEmail(exchange, subjectOfParent(path), body);
    } else if (method.equals("PUT") && path.startsWith("/admin/realms/unify/users/")) {
      handleUpdateUser(exchange, subjectOf(path), body);
    } else if (method.equals("POST") && path.endsWith("/logout")) {
      logoutSubjects.add(subjectOfParent(path));
      respond(exchange, 204, "");
    } else {
      respond(exchange, 404, "");
    }
  }

  private void handleFindUsers(HttpExchange exchange, String query) throws IOException {
    String email = queryParameter(query, "email");
    String subject = email == null ? null : subjectByEmail.get(email);
    String response =
        subject == null ? "[]" : "[{\"id\":\"" + subject + "\",\"email\":\"" + email + "\"}]";
    respond(exchange, 200, response);
  }

  private void handleCreateUser(HttpExchange exchange, String body) throws IOException {
    createUserCount.incrementAndGet();
    synchronized (createdUserBodies) {
      createdUserBodies.add(body);
    }
    JsonNode payload = json.readTree(body);
    String email = payload.path("email").asString();
    String subject = "subject-invite-" + subjectSequence.incrementAndGet();
    subjectByEmail.put(email, subject);
    List<String> actions = new ArrayList<>();
    payload.path("requiredActions").forEach(node -> actions.add(node.asString()));
    usersBySubject.put(subject, new UserState(subject, email, actions));
    exchange.getResponseHeaders().add("Location", baseUrl + "/admin/realms/unify/users/" + subject);
    respond(exchange, 201, "");
  }

  private void handleGetUser(HttpExchange exchange, String subject) throws IOException {
    UserState state = usersBySubject.get(subject);
    if (state == null) {
      respond(exchange, 200, "null");
      return;
    }
    String actions =
        state.requiredActions.stream()
            .map(action -> "\"" + action + "\"")
            .collect(Collectors.joining(",", "[", "]"));
    respond(
        exchange,
        200,
        "{\"id\":\""
            + subject
            + "\",\"email\":\""
            + state.email
            + "\",\"enabled\":"
            + state.enabled
            + ",\"requiredActions\":"
            + actions
            + "}");
  }

  private void handleUpdateUser(HttpExchange exchange, String subject, String body)
      throws IOException {
    UserState state = usersBySubject.get(subject);
    JsonNode payload = json.readTree(body);
    if (state != null) {
      if (payload.has("requiredActions")) {
        List<String> actions = new ArrayList<>();
        payload.path("requiredActions").forEach(node -> actions.add(node.asString()));
        state.requiredActions = actions;
      }
      if (payload.has("enabled")) {
        state.enabled = payload.path("enabled").asBoolean();
      }
    }
    respond(exchange, 204, "");
  }

  private void handleExecuteActionsEmail(HttpExchange exchange, String subject, String body)
      throws IOException {
    activationRequestCount.incrementAndGet();
    synchronized (activationBodies) {
      activationBodies.add(body);
    }
    activationSubjects.add(subject);
    if (failActivation) {
      respond(exchange, 500, "{\"error\":\"smtp unavailable\"}");
    } else {
      respond(exchange, 204, "");
    }
  }

  private static String subjectOf(String path) {
    String segment = path.substring(path.lastIndexOf('/') + 1);
    return URLDecoder.decode(segment, StandardCharsets.UTF_8);
  }

  private static String subjectOfParent(String path) {
    String withoutLast = path.substring(0, path.lastIndexOf('/'));
    return subjectOf(withoutLast);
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

  private static final class UserState {
    private final String id;
    private final String email;
    private volatile List<String> requiredActions;
    private volatile boolean enabled = true;

    private UserState(String id, String email, List<String> requiredActions) {
      this.id = id;
      this.email = email;
      this.requiredActions = new ArrayList<>(requiredActions);
    }
  }
}
