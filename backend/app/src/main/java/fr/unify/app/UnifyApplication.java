package fr.unify.app;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@OpenAPIDefinition(
    info =
        @Info(
            title = "API Unify",
            version = "0.1.0",
            description =
                "Contrat de l'API REST versionnée du backend Unify" + " (préfixe /api/v1)."),
    security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(
    name = "bearerAuth",
    type = SecuritySchemeType.HTTP,
    scheme = "bearer",
    bearerFormat = "JWT",
    description = "Jeton d'accès JWT émis par Keycloak ; l'API est resource server (ADR 0034).")
@SpringBootApplication(scanBasePackages = "fr.unify")
@EntityScan("fr.unify")
@EnableJpaRepositories("fr.unify")
public class UnifyApplication {

  private static final String COMMAND_MODE_PROPERTY = "unify.command-mode";

  public static void main(String[] args) {
    Map<String, String> environment = new HashMap<>();
    environment.put("unify.bootstrap.enabled", System.getenv("UNIFY_BOOTSTRAP_ENABLED"));
    environment.put("unify.audit.verify.enabled", System.getenv("UNIFY_AUDIT_VERIFY_ENABLED"));
    SpringApplication application = createApplication(args, environment, System.getProperties());
    ConfigurableApplicationContext context = application.run(args);
    if (isCommandMode(context.getEnvironment())) {
      context.close();
    }
  }

  static SpringApplication createApplication(
      String[] args, Map<String, String> environment, Properties systemProperties) {
    SpringApplication application = new SpringApplication(UnifyApplication.class);
    if (isCommandMode(args, environment, systemProperties)) {
      application.setWebApplicationType(WebApplicationType.NONE);
      application.setDefaultProperties(Map.of(COMMAND_MODE_PROPERTY, "true"));
    }
    return application;
  }

  /**
   * Détecte un mode commande explicite (amorçage du premier Administrateur ou vérification de la
   * chaîne d'audit) afin de ne pas démarrer de serveur HTTP : la commande s'exécute puis le
   * processus se termine. L'amorçage exige un argument de ligne de commande ou une propriété
   * système ; la variable d'environnement {@code UNIFY_BOOTSTRAP_ENABLED=true} active en revanche
   * le runner d'amorçage au démarrage du serveur web (pile Compose).
   */
  static boolean isCommandMode(
      String[] args, Map<String, String> environment, Properties systemProperties) {
    return isPropertyEnabled(args, environment, systemProperties, "unify.audit.verify.enabled")
        || isPropertyEnabled(args, null, systemProperties, "unify.bootstrap.enabled");
  }

  /**
   * Mode commande résolu dans l'environnement Spring (marqueur posé par {@link #main}, ou
   * vérification de chaîne demandée par configuration Spring).
   */
  static boolean isCommandMode(Environment environment) {
    String value = environment.getProperty(COMMAND_MODE_PROPERTY);
    if (value != null && parseBoolean(value)) {
      return true;
    }
    String verify = environment.getProperty("unify.audit.verify.enabled");
    return verify != null && parseBoolean(verify);
  }

  private static boolean isPropertyEnabled(
      String[] args,
      Map<String, String> environment,
      Properties systemProperties,
      String property) {
    if (args != null) {
      String prefix = "--" + property;
      for (String arg : args) {
        if (arg == null) {
          continue;
        }
        if (arg.equals(prefix)) {
          return true;
        }
        if (arg.startsWith(prefix + "=")) {
          return parseBoolean(arg.substring(prefix.length() + 1));
        }
      }
    }
    if (systemProperties != null) {
      String value = systemProperties.getProperty(property);
      if (value != null) {
        return parseBoolean(value);
      }
    }
    if (environment != null) {
      String value = environment.get(property);
      if (value != null) {
        return parseBoolean(value);
      }
    }
    return false;
  }

  private static boolean parseBoolean(String value) {
    return Boolean.parseBoolean(value.trim());
  }
}
