package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KeycloakRealmConfigurationTest {

  private static final Pattern VISIBLE_TEXT_ATTRIBUTE =
      Pattern.compile("\\b(?:alt|title|aria-label|placeholder)\\s*=\\s*\"(.*?)\"(?=\\s|/?>)");

  private static JsonNode realm;

  @BeforeAll
  static void loadRealm() throws IOException {
    JsonMapper jsonMapper = JsonMapper.builder().build();
    realm =
        jsonMapper.readTree(
            TestRepository.root().resolve("infra/keycloak/realm-unify.json").toFile());
  }

  @Test
  void configuresSingleRealmWithoutRegistrationOrFederation() {
    assertThat(realm.path("realm").asString()).isEqualTo("unify");
    assertThat(realm.path("enabled").asBoolean()).isTrue();
    assertThat(realm.path("registrationAllowed").asBoolean()).isFalse();
    assertThat(realm.path("editUsernameAllowed").asBoolean()).isFalse();
    assertThat(realm.path("loginWithEmailAllowed").asBoolean()).isTrue();
    assertThat(realm.path("registrationEmailAsUsername").asBoolean()).isTrue();
    assertThat(realm.path("attributes").path("unifyWebBaseUrl").asString())
        .isEqualTo("${WEB_BASE_URL}");
    assertThat(realm.path("resetPasswordAllowed").asBoolean()).isTrue();
    assertThat(realm.path("verifyEmail").asBoolean()).isTrue();
    assertThat(realm.path("identityProviders").isEmpty()).isTrue();
    assertThat(realm.path("identityProviderMappers").isEmpty()).isTrue();
  }

  @Test
  void appliesSessionTokenAndPasswordPolicyFromAdr0028() {
    assertThat(realm.path("accessTokenLifespan").asInt()).isEqualTo(900);
    assertThat(realm.path("ssoSessionIdleTimeout").asInt()).isEqualTo(2_592_000);
    assertThat(realm.path("ssoSessionMaxLifespan").asInt()).isEqualTo(7_776_000);
    assertThat(realm.path("revokeRefreshToken").asBoolean()).isTrue();
    assertThat(realm.path("refreshTokenMaxReuse").asInt()).isZero();
    assertThat(realm.path("actionTokenGeneratedByUserLifespan").asInt()).isEqualTo(3600);
    assertThat(realm.path("bruteForceProtected").asBoolean()).isTrue();
    assertThat(realm.path("permanentLockout").asBoolean()).isFalse();
    assertThat(realm.path("failureFactor").asInt()).isEqualTo(5);
    assertThat(realm.path("passwordPolicy").asString())
        .contains("length(12)")
        .contains("hashAlgorithm(argon2)")
        .contains("passwordBlacklist(compromised-passwords.txt)");
    assertThat(realm.path("otpPolicyType").asString()).isEqualTo("totp");
    assertThat(realm.path("otpPolicyAlgorithm").asString()).isEqualTo("HmacSHA1");
  }

  @Test
  void enablesFrenchArabicAndEnglishThemesAndBackupEvents() {
    assertThat(realm.path("eventsEnabled").asBoolean()).isTrue();
    assertThat(realm.path("adminEventsEnabled").asBoolean()).isTrue();
    assertThat(texts(realm.path("eventsListeners"))).contains("jboss-logging", "unify-auth-events");
    assertThat(realm.path("internationalizationEnabled").asBoolean()).isTrue();
    assertThat(texts(realm.path("supportedLocales"))).containsExactlyInAnyOrder("fr", "ar", "en");
    assertThat(realm.path("defaultLocale").asString()).isEqualTo("fr");
    assertThat(realm.path("loginTheme").asString()).isEqualTo("unify");
    assertThat(realm.path("emailTheme").asString()).isEqualTo("unify");
  }

  @Test
  void declaresFrenchArabicAndEnglishLocalesOnLoginAndEmailThemes() {
    assertThat(themeLocales("login")).containsExactlyInAnyOrder("fr", "ar", "en");
    assertThat(themeLocales("email")).containsExactlyInAnyOrder("fr", "ar", "en");
  }

  @Test
  void providesIdenticalNonEmptyCustomMessagesInFrenchArabicAndEnglishForBothThemes() {
    assertMessageParity("login");
    assertMessageParity("email");
  }

  @Test
  void providesExpectedEnglishCustomMessagesForBothThemes() {
    assertThat(loadMessages("login", "en"))
        .containsEntry("unifyBrandName", "Unify")
        .containsEntry("unifyTagline", "Association management")
        .containsEntry("loginAccountTitle", "Sign in to Unify")
        .containsEntry("loginTitle", "Sign in to {0}")
        .containsEntry("backToLogin", "Back to login");
    assertThat(loadMessages("email", "en"))
        .containsEntry("unifyBrandName", "Unify")
        .containsEntry("unifyTagline", "Association management")
        .containsEntry("unifyEmailFooter", "This technical email was sent by Unify.")
        .containsEntry("emailVerificationSubject", "Unify — Verify your email address")
        .containsEntry("passwordResetSubject", "Unify — Reset your password")
        .containsEntry("executeActionsSubject", "Unify — Action required on your account");
  }

  @Test
  void keepsCustomTemplatesFreeOfHardcodedTextOutsideMessageKeys() throws IOException {
    List<Path> templates;
    try (Stream<Path> paths = Files.walk(themesRoot())) {
      templates = paths.filter(path -> path.toString().endsWith(".ftl")).sorted().toList();
    }
    assertThat(templates).isNotEmpty();
    for (Path template : templates) {
      String content = Files.readString(template, StandardCharsets.UTF_8);
      String leftover = stripMessageExpressionsAndMarkup(content);
      assertThat(leftover)
          .as("texte codé en dur dans %s", template.getFileName())
          .doesNotContainPattern("\\p{L}");
      assertNoHardcodedVisibleAttributeText(template, content);
    }
  }

  @Test
  void readsSmtpRelayAndSenderFromEnvironmentOnly() {
    JsonNode smtp = realm.path("smtpServer");
    assertThat(smtp.path("host").asString()).isEqualTo("${SMTP_HOST}");
    assertThat(smtp.path("port").asString()).isEqualTo("${SMTP_PORT}");
    assertThat(smtp.path("from").asString()).isEqualTo("${SMTP_FROM}");
    assertThat(smtp.path("fromDisplayName").asString()).isEqualTo("${SMTP_FROM_DISPLAY_NAME}");
    assertThat(smtp.path("auth").asString()).isEqualTo("${SMTP_AUTH}");
    assertThat(smtp.path("user").asString()).isEqualTo("${SMTP_USER}");
    assertThat(smtp.path("password").asString()).isEqualTo("${SMTP_PASSWORD}");
    assertThat(smtp.path("starttls").asString()).isEqualTo("${SMTP_STARTTLS}");
    assertThat(smtp.path("ssl").asString()).isEqualTo("${SMTP_SSL}");
  }

  @Test
  void declaresPublicPkceClientsAndBackendServiceAccount() {
    JsonNode web = client("unify-web");
    assertThat(web.path("publicClient").asBoolean()).isTrue();
    assertThat(web.path("standardFlowEnabled").asBoolean()).isTrue();
    assertThat(web.path("implicitFlowEnabled").asBoolean()).isFalse();
    assertThat(web.path("directAccessGrantsEnabled").asBoolean()).isFalse();
    assertThat(web.path("secret").isMissingNode()).isTrue();
    assertThat(web.path("attributes").path("pkce.code.challenge.method").asString())
        .isEqualTo("S256");
    assertThat(texts(web.path("redirectUris"))).containsExactly("${WEB_BASE_URL}/*");

    JsonNode mobile = client("unify-mobile");
    assertThat(mobile.path("publicClient").asBoolean()).isTrue();
    assertThat(mobile.path("standardFlowEnabled").asBoolean()).isTrue();
    assertThat(mobile.path("secret").isMissingNode()).isTrue();
    assertThat(mobile.path("attributes").path("pkce.code.challenge.method").asString())
        .isEqualTo("S256");
    assertThat(texts(mobile.path("redirectUris"))).containsExactly("${MOBILE_REDIRECT_URI}");

    JsonNode backend = client("unify-backend");
    assertThat(backend.path("publicClient").asBoolean()).isFalse();
    assertThat(backend.path("serviceAccountsEnabled").asBoolean()).isTrue();
    assertThat(backend.path("secret").asString()).isEqualTo("${KEYCLOAK_BACKEND_CLIENT_SECRET}");
    assertThat(backend.path("fullScopeAllowed").asBoolean()).isTrue();
    assertThat(texts(backend.path("defaultClientScopes"))).contains("kc-admin-api");
    assertThat(backend.path("standardFlowEnabled").asBoolean()).isFalse();

    JsonNode serviceAccount = realm.path("users").get(0);
    assertThat(serviceAccount.path("serviceAccountClientId").asString()).isEqualTo("unify-backend");
    assertThat(texts(serviceAccount.path("clientRoles").path("realm-management")))
        .contains("manage-users", "view-users", "query-users");
  }

  @Test
  void wiresBrowserFlowWithTotpAndRecoveryCodes() {
    assertThat(realm.path("browserFlow").asString()).isEqualTo("unify-browser");
    JsonNode twoFactor = flow("unify-conditional-2fa");
    assertThat(executions(twoFactor))
        .anySatisfy(execution -> {
          assertThat(execution.path("authenticator").asString()).isEqualTo("auth-otp-form");
          assertThat(execution.path("requirement").asString()).isEqualTo("ALTERNATIVE");
        })
        .anySatisfy(execution -> {
          assertThat(execution.path("authenticator").asString())
              .isEqualTo("auth-recovery-authn-code-form");
          assertThat(execution.path("requirement").asString()).isEqualTo("ALTERNATIVE");
        });

    JsonNode configureTotp = requiredAction("CONFIGURE_TOTP");
    assertThat(configureTotp.path("enabled").asBoolean()).isTrue();
    assertThat(configureTotp.path("config").path("add-recovery-codes").asString())
        .isEqualTo("true");
    assertThat(requiredAction("CONFIGURE_RECOVERY_AUTHN_CODES").path("enabled").asBoolean())
        .isTrue();
  }

  private static Path themesRoot() {
    return TestRepository.root().resolve("infra/keycloak/themes/unify");
  }

  private static List<String> themeLocales(String theme) {
    Properties properties = loadProperties(themesRoot().resolve(theme).resolve("theme.properties"));
    return Arrays.stream(properties.getProperty("locales", "").split(","))
        .map(String::trim)
        .filter(locale -> !locale.isEmpty())
        .toList();
  }

  private static void assertMessageParity(String theme) {
    Map<String, String> reference = loadMessages(theme, "fr");
    assertThat(reference).as("messages %s fr", theme).isNotEmpty();
    for (String locale : themeLocales(theme)) {
      Map<String, String> messages = loadMessages(theme, locale);
      assertThat(messages.keySet())
          .as("clés %s %s", theme, locale)
          .containsExactlyInAnyOrderElementsOf(reference.keySet());
      assertThat(messages.values())
          .as("valeurs non vides %s %s", theme, locale)
          .allSatisfy(value -> assertThat(value).isNotBlank());
    }
  }

  private static Map<String, String> loadMessages(String theme, String locale) {
    Properties properties =
        loadProperties(
            themesRoot().resolve(theme).resolve("messages/messages_" + locale + ".properties"));
    Map<String, String> messages = new TreeMap<>();
    properties.stringPropertyNames().forEach(key -> messages.put(key, properties.getProperty(key)));
    return messages;
  }

  private static Properties loadProperties(Path path) {
    Properties properties = new Properties();
    try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
      properties.load(reader);
    } catch (IOException exception) {
      throw new IllegalStateException("Fichier de thème illisible : " + path, exception);
    }
    return properties;
  }

  private static String stripMessageExpressionsAndMarkup(String template) {
    return stripExpressions(template)
        .replaceAll("(?s)<#--.*?-->", " ")
        .replaceAll("(?s)<script\\b[^>]*>.*?</script>", " ")
        .replaceAll("(?s)<style\\b[^>]*>.*?</style>", " ")
        .replaceAll("</?#[^>]*>", " ")
        .replaceAll("</?@[^>]*>", " ")
        .replaceAll("(?s)<[^>]*>", " ");
  }

  private static String stripExpressions(String text) {
    return text.replaceAll("\\$\\{(?:[^{}]|\\{[^{}]*\\})*\\}", " ");
  }

  private static void assertNoHardcodedVisibleAttributeText(Path template, String content) {
    Matcher matcher = VISIBLE_TEXT_ATTRIBUTE.matcher(content);
    while (matcher.find()) {
      assertThat(stripExpressions(matcher.group(1)))
          .as("attribut texte codé en dur dans %s : %s", template.getFileName(), matcher.group())
          .doesNotContainPattern("\\p{L}");
    }
  }

  private static JsonNode client(String clientId) {
    return StreamSupport.stream(realm.path("clients").spliterator(), false)
        .filter(client -> client.path("clientId").asString().equals(clientId))
        .findFirst()
        .orElseThrow(() -> new AssertionError("Client absent du realm : " + clientId));
  }

  private static JsonNode flow(String alias) {
    return StreamSupport.stream(realm.path("authenticationFlows").spliterator(), false)
        .filter(flow -> flow.path("alias").asString().equals(alias))
        .findFirst()
        .orElseThrow(() -> new AssertionError("Flux absent du realm : " + alias));
  }

  private static List<JsonNode> executions(JsonNode flow) {
    return StreamSupport.stream(flow.path("authenticationExecutions").spliterator(), false)
        .toList();
  }

  private static JsonNode requiredAction(String alias) {
    return StreamSupport.stream(realm.path("requiredActions").spliterator(), false)
        .filter(action -> action.path("alias").asString().equals(alias))
        .findFirst()
        .orElseThrow(() -> new AssertionError("Action requise absente : " + alias));
  }

  private static List<String> texts(JsonNode array) {
    return StreamSupport.stream(array.spliterator(), false).map(JsonNode::asString).toList();
  }
}
