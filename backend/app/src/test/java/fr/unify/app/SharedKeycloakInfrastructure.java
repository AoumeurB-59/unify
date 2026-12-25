package fr.unify.app;

import java.time.Duration;
import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * Instance Keycloak réelle et Mailpit partagées par les tests d'intégration qui en ont besoin
 * (realm, thème, anti-force brute, API Admin réelle). Chargée à la demande, une seule fois par
 * exécution Surefire.
 */
final class SharedKeycloakInfrastructure {

  static final String ADMIN_PASSWORD = "change-me-local-dev";
  static final String BACKEND_SECRET = "change-me-local-dev";
  static final GenericContainer<?> MAILPIT;
  static final GenericContainer<?> KEYCLOAK;

  static {
    MAILPIT =
        new GenericContainer<>("axllent/mailpit:v1.35.1")
            .withExposedPorts(1025, 8025)
            .withNetwork(Network.SHARED)
            .withNetworkAliases("mailpit")
            .waitingFor(Wait.forHttp("/readyz").forPort(8025));
    KEYCLOAK =
        new GenericContainer<>("quay.io/keycloak/keycloak:26.8.3")
            .withCommand("start-dev", "--import-realm")
            .withExposedPorts(8080, 9000)
            .withNetwork(Network.SHARED)
            .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
            .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", ADMIN_PASSWORD)
            .withEnv("KC_HEALTH_ENABLED", "true")
            .withEnv("SMTP_HOST", "mailpit")
            .withEnv("SMTP_PORT", "1025")
            .withEnv("SMTP_FROM", "no-reply@unify.local")
            .withEnv("SMTP_FROM_DISPLAY_NAME", "Unify")
            .withEnv("SMTP_REPLY_TO", "no-reply@unify.local")
            .withEnv("SMTP_AUTH", "false")
            .withEnv("SMTP_USER", "")
            .withEnv("SMTP_PASSWORD", "")
            .withEnv("SMTP_STARTTLS", "false")
            .withEnv("SMTP_SSL", "false")
            .withEnv("WEB_BASE_URL", "http://localhost:5173")
            .withEnv("MOBILE_REDIRECT_URI", "unifymobile://auth/callback")
            .withEnv("KEYCLOAK_BACKEND_CLIENT_SECRET", BACKEND_SECRET)
            .withFileSystemBind(
                TestRepository.root().resolve("infra/keycloak/realm-unify.json").toString(),
                "/opt/keycloak/data/import/realm-unify.json",
                BindMode.READ_ONLY)
            .withFileSystemBind(
                TestRepository.root().resolve("infra/keycloak/themes/unify").toString(),
                "/opt/keycloak/themes/unify",
                BindMode.READ_ONLY)
            .withFileSystemBind(
                TestRepository.root().resolve("infra/keycloak/password-blacklists").toString(),
                "/opt/keycloak/data/password-blacklists",
                BindMode.READ_ONLY)
            .waitingFor(
                Wait.forHttp("/health/ready")
                    .forPort(9000)
                    .withStartupTimeout(Duration.ofMinutes(10)));
    MAILPIT.start();
    KEYCLOAK.start();
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  KEYCLOAK.stop();
                  MAILPIT.stop();
                },
                "shared-keycloak-infrastructure-shutdown"));
  }

  private SharedKeycloakInfrastructure() {}
}
