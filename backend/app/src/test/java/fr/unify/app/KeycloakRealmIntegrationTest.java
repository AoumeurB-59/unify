package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.IdentityProviderUser;
import fr.unify.identity.infrastructure.keycloak.KeycloakAdminAdapter;
import fr.unify.identity.infrastructure.keycloak.KeycloakAdminProperties;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Vérifie le realm Keycloak réellement importé : configuration en code, résolution des variables
 * d'environnement, thèmes FR/AR/EN (arabe RTL, anglais LTR) et API Admin avec le client de service.
 * Exige Docker (comme les tests Testcontainers PostgreSQL).
 */
class KeycloakRealmIntegrationTest {

  private static final String REALM = "unify";
  private static final String ADMIN_PASSWORD = "change-me-local-dev";
  private static final String BACKEND_SECRET = "change-me-local-dev";
  private static final String STRONG_PASSWORD = "Phrase-de-passe-Unify-2026!";

  private static final GenericContainer<?> MAILPIT = SharedKeycloakInfrastructure.MAILPIT;
  private static final GenericContainer<?> KEYCLOAK = SharedKeycloakInfrastructure.KEYCLOAK;

  private final HttpClient http = HttpClient.newHttpClient();
  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void importsRealmConfiguredAsCodeWithEnvironmentResolution() throws Exception {
    String adminToken = adminToken();
    JsonNode realm = getJson("/admin/realms/" + REALM, adminToken);

    assertThat(realm.path("realm").asString()).isEqualTo(REALM);
    assertThat(realm.path("registrationAllowed").asBoolean()).isFalse();
    assertThat(realm.path("loginWithEmailAllowed").asBoolean()).isTrue();
    assertThat(realm.path("registrationEmailAsUsername").asBoolean()).isTrue();
    assertThat(realm.path("resetPasswordAllowed").asBoolean()).isTrue();
    assertThat(realm.path("verifyEmail").asBoolean()).isTrue();
    assertThat(realm.path("accessTokenLifespan").asInt()).isEqualTo(900);
    assertThat(realm.path("ssoSessionIdleTimeout").asInt()).isEqualTo(2_592_000);
    assertThat(realm.path("ssoSessionMaxLifespan").asInt()).isEqualTo(7_776_000);
    assertThat(realm.path("revokeRefreshToken").asBoolean()).isTrue();
    assertThat(realm.path("refreshTokenMaxReuse").asInt()).isZero();
    assertThat(realm.path("actionTokenGeneratedByUserLifespan").asInt()).isEqualTo(3600);
    assertThat(realm.path("bruteForceProtected").asBoolean()).isTrue();
    assertThat(realm.path("failureFactor").asInt()).isEqualTo(5);
    assertThat(realm.path("passwordPolicy").asString())
        .contains("length(12)")
        .contains("hashAlgorithm(argon2)")
        .contains("passwordBlacklist(compromised-passwords.txt)");
    assertThat(realm.path("eventsEnabled").asBoolean()).isTrue();
    assertThat(realm.path("eventsListeners").toString())
        .contains("jboss-logging", "unify-auth-events");
    assertThat(realm.path("internationalizationEnabled").asBoolean()).isTrue();
    assertThat(texts(realm.path("supportedLocales"))).containsExactlyInAnyOrder("fr", "ar", "en");
    assertThat(realm.path("defaultLocale").asString()).isEqualTo("fr");
    assertThat(realm.path("loginTheme").asString()).isEqualTo("unify");
    assertThat(realm.path("emailTheme").asString()).isEqualTo("unify");
    assertThat(realm.path("attributes").path("unifyWebBaseUrl").asString())
        .isEqualTo("http://localhost:5173");
    assertThat(realm.path("browserFlow").asString()).isEqualTo("unify-browser");
    assertThat(realm.path("smtpServer").path("host").asString()).isEqualTo("mailpit");
    assertThat(realm.path("smtpServer").path("port").asString()).isEqualTo("1025");
    assertThat(realm.path("smtpServer").path("from").asString()).isEqualTo("no-reply@unify.local");
    assertThat(realm.path("smtpServer").path("ssl").asString()).isEqualTo("false");

    JsonNode identityProviders =
        getJson("/admin/realms/" + REALM + "/identity-provider/instances", adminToken);
    assertThat(identityProviders.isEmpty()).isTrue();

    JsonNode clients = getJson("/admin/realms/" + REALM + "/clients", adminToken);
    JsonNode web = client(clients, "unify-web");
    assertThat(web.path("publicClient").asBoolean()).isTrue();
    assertThat(web.path("standardFlowEnabled").asBoolean()).isTrue();
    assertThat(web.path("attributes").path("pkce.code.challenge.method").asString())
        .isEqualTo("S256");
    assertThat(web.path("redirectUris").get(0).asString()).isEqualTo("http://localhost:5173/*");
    JsonNode mobile = client(clients, "unify-mobile");
    assertThat(mobile.path("publicClient").asBoolean()).isTrue();
    assertThat(mobile.path("redirectUris").get(0).asString())
        .isEqualTo("unifymobile://auth/callback");
    JsonNode backend = client(clients, "unify-backend");
    assertThat(backend.path("publicClient").asBoolean()).isFalse();
    assertThat(backend.path("serviceAccountsEnabled").asBoolean()).isTrue();

    JsonNode executions =
        getJson(
            "/admin/realms/" + REALM + "/authentication/flows/unify-browser/executions",
            adminToken);
    assertThat(executions.toString()).contains("auth-otp-form", "auth-recovery-authn-code-form");

    JsonNode configureTotp =
        getJson(
            "/admin/realms/" + REALM + "/authentication/required-actions/CONFIGURE_TOTP",
            adminToken);
    assertThat(configureTotp.path("enabled").asBoolean()).isTrue();
    assertThat(configureTotp.path("config").path("add-recovery-codes").asString())
        .isEqualTo("true");
  }

  @Test
  void rendersBrandedFrenchArabicAndEnglishLoginPagesWithExpectedDirection() throws Exception {
    String arabicPage = loginPage("ar");
    assertThat(arabicPage)
        .contains("lang=\"ar\"")
        .contains("dir=\"rtl\"")
        .contains("unify-logo.svg")
        .contains("إدارة الجمعية");

    String frenchPage = loginPage("fr");
    assertThat(frenchPage)
        .contains("lang=\"fr\"")
        .contains("dir=\"ltr\"")
        .contains("Connexion à Unify");

    String englishPage = loginPage("en");
    assertThat(englishPage)
        .contains("lang=\"en\"")
        .contains("dir=\"ltr\"")
        .contains("unify-logo.svg")
        .contains("Association management")
        .contains("Sign in to Unify")
        .doesNotContain("lang=\"fr\"")
        .doesNotContain("lang=\"ar\"");
  }

  @Test
  void temporarilyLocksAccountAfterRepeatedFailedLogins() throws Exception {
    String adminToken = adminToken();
    String email = uniqueEmail("bruteforce");
    String userId = createUser(adminToken, email);
    assertThat(resetPassword(adminToken, userId, STRONG_PASSWORD).status()).isEqualTo(204);

    for (int attempt = 0; attempt < 5; attempt++) {
      Response failed = passwordLogin(email, "Mauvais-mot-de-passe-2026!");
      assertThat(failed.status()).isIn(400, 401);
      assertThat(failed.body()).contains("invalid_grant");
    }

    Response locked = passwordLogin(email, STRONG_PASSWORD);
    assertThat(locked.status()).isIn(400, 401);
    assertThat(locked.body()).contains("invalid_grant");

    JsonNode status =
        getJson(
            "/admin/realms/" + REALM + "/attack-detection/brute-force/users/" + userId, adminToken);
    assertThat(status.path("disabled").asBoolean()).isTrue();
    assertThat(status.path("numFailures").asInt()).isPositive();
  }

  private Response passwordLogin(String email, String password) throws Exception {
    return form(
        "/realms/" + REALM + "/protocol/openid-connect/token",
        Map.of(
            "grant_type", "password",
            "client_id", "admin-cli",
            "username", email,
            "password", password,
            "scope", "openid"));
  }

  @Test
  void enforcesPasswordPolicyWithLocalBlacklist() throws Exception {
    String adminToken = adminToken();
    String email = uniqueEmail("policypolicy");
    String userId = createUser(adminToken, email);

    Response shortPassword = resetPassword(adminToken, userId, "court123");
    assertThat(shortPassword.status()).isEqualTo(400);
    assertThat(shortPassword.body()).contains("invalidPasswordMinLengthMessage");

    Response blacklisted = resetPassword(adminToken, userId, "password1234");
    assertThat(blacklisted.status()).isEqualTo(400);
    assertThat(blacklisted.body()).contains("invalidPasswordBlacklistedMessage");

    Response strong = resetPassword(adminToken, userId, STRONG_PASSWORD);
    assertThat(strong.status()).isEqualTo(204);
  }

  @Test
  void appliesMfaRequirementAndRevokesSessionsThroughServiceAccountAdminApi() throws Exception {
    String adminToken = adminToken();
    String email = uniqueEmail("adminapi");
    String userId = createUser(adminToken, email);
    assertThat(resetPassword(adminToken, userId, STRONG_PASSWORD).status()).isEqualTo(204);

    String refreshToken =
        form(
                "/realms/" + REALM + "/protocol/openid-connect/token",
                Map.of(
                    "grant_type",
                    "password",
                    "client_id",
                    "admin-cli",
                    "username",
                    email,
                    "password",
                    STRONG_PASSWORD,
                    "scope",
                    "openid"))
            .json()
            .path("refresh_token")
            .asString();
    assertThat(refreshToken).isNotBlank();

    KeycloakAdminAdapter adminClient = backendAdminClient();

    adminClient.requireMfa(userId);
    JsonNode user = getJson("/admin/realms/" + REALM + "/users/" + userId, adminToken);
    assertThat(user.path("requiredActions").toString()).contains("CONFIGURE_TOTP");

    adminClient.revokeSessions(userId);
    Response refresh = refresh(refreshToken);
    assertThat(refresh.status()).isEqualTo(400);
    assertThat(refresh.body()).contains("invalid_grant");
  }

  @Test
  void createsUserSendsOneTimeActivationEmailAndRequiresMfaThroughServiceAccountAdminApi()
      throws Exception {
    KeycloakAdminAdapter adminClient = backendAdminClient();
    String email = uniqueEmail("amorcage");

    assertThat(adminClient.findUserByEmail(email)).isEmpty();
    String subject = adminClient.createUser(new IdentityProviderUser(email, "Premier", "Admin"));

    assertThat(subject).isNotBlank();
    assertThat(adminClient.findUserByEmail(email)).contains(subject);
    JsonNode created = getJson("/admin/realms/" + REALM + "/users/" + subject, adminToken());
    assertThat(created.path("email").asString()).isEqualTo(email);
    assertThat(created.path("firstName").asString()).isEqualTo("Premier");
    assertThat(created.path("lastName").asString()).isEqualTo("Admin");
    assertThat(created.path("enabled").asBoolean()).isTrue();
    assertThat(created.path("emailVerified").asBoolean()).isFalse();
    assertThat(created.path("requiredActions").toString())
        .contains("UPDATE_PASSWORD", "VERIFY_EMAIL");
    assertThat(created.path("credentials").isEmpty()).isTrue();

    adminClient.requireMfa(subject);
    JsonNode userWithMfa = getJson("/admin/realms/" + REALM + "/users/" + subject, adminToken());
    assertThat(userWithMfa.path("requiredActions").toString()).contains("CONFIGURE_TOTP");

    adminClient.sendActivationEmail(subject);
    JsonNode message = awaitMailpitMessageFor(email);
    assertThat(message.path("Subject").asString())
        .isEqualTo("Unify — Action requise sur votre compte");
    Response detail = mailpitGet("/api/v1/message/" + message.path("ID").asString());
    assertThat(detail.status()).isEqualTo(200);
    assertThat(detail.body()).contains("login-actions/action-token");
  }

  @Test
  void sendsEnglishActionEmailForUserWhoseLocaleIsEnglish() throws Exception {
    String adminToken = adminToken();
    KeycloakAdminAdapter adminClient = backendAdminClient();
    String email = uniqueEmail("english");
    IdentityProviderUser identity = new IdentityProviderUser(email, "Jane", "Doe");
    String subject = adminClient.createUser(identity);
    setUserLocale(adminToken, subject, identity, "en");

    adminClient.sendActivationEmail(subject);
    JsonNode message = awaitMailpitMessageFor(email);
    assertThat(message.path("Subject").asString())
        .isEqualTo("Unify — Action required on your account");
    Response detail = mailpitGet("/api/v1/message/" + message.path("ID").asString());
    assertThat(detail.status()).isEqualTo(200);
    String html = json.readTree(detail.body()).path("HTML").asString();
    assertThat(html)
        .contains("lang=\"en\"")
        .contains("dir=\"ltr\"")
        .contains("Association management")
        .contains("This technical email was sent by Unify.")
        .doesNotContain("lang=\"fr\"")
        .doesNotContain("lang=\"ar\"")
        .doesNotContain("Gestion associative")
        .doesNotContain("Cet e-mail technique");
  }

  private KeycloakAdminAdapter backendAdminClient() {
    return new KeycloakAdminAdapter(
        new KeycloakAdminProperties(baseUrl(), REALM, "unify-backend", BACKEND_SECRET));
  }

  private void setUserLocale(
      String adminToken, String userId, IdentityProviderUser identity, String locale)
      throws Exception {
    Map<String, Object> user = new LinkedHashMap<>();
    user.put("username", identity.email());
    user.put("email", identity.email());
    user.put("firstName", identity.firstName());
    user.put("lastName", identity.lastName());
    user.put("enabled", true);
    user.put("emailVerified", false);
    user.put("requiredActions", List.of("UPDATE_PASSWORD", "VERIFY_EMAIL"));
    user.put("attributes", Map.of("locale", List.of(locale)));
    Response response =
        send("PUT", "/admin/realms/" + REALM + "/users/" + userId, adminToken, user);
    assertThat(response.status()).as(response.body()).isEqualTo(204);
  }

  private static List<String> texts(JsonNode array) {
    return StreamSupport.stream(array.spliterator(), false).map(JsonNode::asString).toList();
  }

  private JsonNode awaitMailpitMessageFor(String email) throws Exception {
    long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
    while (System.nanoTime() < deadline) {
      Response response = mailpitGet("/api/v1/messages");
      if (response.status() == 200) {
        JsonNode messages = json.readTree(response.body()).path("messages");
        for (JsonNode message : messages) {
          for (JsonNode recipient : message.path("To")) {
            if (email.equals(recipient.path("Address").asString())) {
              return message;
            }
          }
        }
      }
      Thread.sleep(250);
    }
    throw new AssertionError("Aucun e-mail d'activation reçu dans Mailpit pour " + email);
  }

  private Response mailpitGet(String path) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(mailpitUrl(path)))
            .GET()
            .timeout(Duration.ofSeconds(10))
            .build();
    return execute(request);
  }

  private String mailpitUrl(String path) {
    return "http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path;
  }

  private String loginPage(String locale) throws Exception {
    String challenge = "abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvw";
    String query =
        "client_id=unify-web"
            + "&redirect_uri="
            + encode("http://localhost:5173/auth/callback")
            + "&response_type=code&scope=openid&code_challenge="
            + challenge
            + "&code_challenge_method=S256&ui_locales="
            + locale;
    Response response = get("/realms/" + REALM + "/protocol/openid-connect/auth?" + query, null);
    assertThat(response.status()).isEqualTo(200);
    return response.body();
  }

  private String adminToken() throws Exception {
    return form(
            "/realms/master/protocol/openid-connect/token",
            Map.of(
                "grant_type",
                "password",
                "client_id",
                "admin-cli",
                "username",
                "admin",
                "password",
                ADMIN_PASSWORD))
        .json()
        .path("access_token")
        .asString();
  }

  private String createUser(String adminToken, String email) throws Exception {
    Response response =
        send(
            "POST",
            "/admin/realms/" + REALM + "/users",
            adminToken,
            Map.of(
                "username",
                email,
                "email",
                email,
                "firstName",
                "Test",
                "lastName",
                "Utilisateur",
                "enabled",
                true,
                "emailVerified",
                true));
    assertThat(response.status()).isEqualTo(201);
    JsonNode users =
        getJson(
            "/admin/realms/" + REALM + "/users?email=" + encode(email) + "&exact=true", adminToken);
    return users.get(0).path("id").asString();
  }

  private Response resetPassword(String adminToken, String userId, String password)
      throws Exception {
    return send(
        "PUT",
        "/admin/realms/" + REALM + "/users/" + userId + "/reset-password",
        adminToken,
        Map.of("type", "password", "value", password, "temporary", false));
  }

  private Response refresh(String refreshToken) throws Exception {
    return sendForm(
        "/realms/" + REALM + "/protocol/openid-connect/token",
        Map.of(
            "grant_type",
            "refresh_token",
            "client_id",
            "admin-cli",
            "refresh_token",
            refreshToken));
  }

  private JsonNode getJson(String path, String bearerToken) throws Exception {
    Response response = get(path, bearerToken);
    assertThat(response.status()).as("GET %s -> %s", path, response.body()).isEqualTo(200);
    return json.readTree(response.body());
  }

  private Response get(String path, String bearerToken) throws Exception {
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(URI.create(baseUrl() + path)).GET().timeout(Duration.ofSeconds(30));
    if (bearerToken != null) {
      builder.header("Authorization", "Bearer " + bearerToken);
    }
    return execute(builder.build());
  }

  private Response send(String method, String path, String bearerToken, Object body)
      throws Exception {
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(URI.create(baseUrl() + path))
            .header("Authorization", "Bearer " + bearerToken)
            .header("Content-Type", "application/json")
            .timeout(Duration.ofSeconds(30))
            .method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
    return execute(builder.build());
  }

  private Response form(String path, Map<String, String> values) throws Exception {
    return sendForm(path, values);
  }

  private Response sendForm(String path, Map<String, String> values) throws Exception {
    String body =
        values.entrySet().stream()
            .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
            .collect(Collectors.joining("&"));
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(baseUrl() + path))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .timeout(Duration.ofSeconds(30))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    return execute(request);
  }

  private Response execute(HttpRequest request) throws IOException, InterruptedException {
    HttpResponse<String> response =
        http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    return new Response(response.statusCode(), response.body());
  }

  private String baseUrl() {
    return "http://" + KEYCLOAK.getHost() + ":" + KEYCLOAK.getMappedPort(8080);
  }

  private JsonNode client(JsonNode clients, String clientId) {
    for (JsonNode client : clients) {
      if (clientId.equals(client.path("clientId").asString())) {
        return client;
      }
    }
    throw new AssertionError("Client absent du realm importé : " + clientId);
  }

  private static String uniqueEmail(String prefix) {
    return prefix + "." + UUID.randomUUID() + "@example.test";
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private record Response(int status, String body) {

    JsonNode json() {
      return JsonMapper.builder().build().readTree(body);
    }
  }
}
