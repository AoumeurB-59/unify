package fr.unify.app;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import java.util.HashMap;
import java.util.List;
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

  private static final List<String> COMMAND_MODE_PROPERTIES =
      List.of("unify.bootstrap.enabled", "unify.audit.verify.enabled");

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
    }
    return application;
  }

  /**
   * Détecte un mode commande (amorçage du premier Administrateur ou vérification de la chaîne
   * d'audit) afin de ne pas démarrer de serveur HTTP : la commande s'exécute puis le processus se
   * termine.
   */
  static boolean isCommandMode(
      String[] args, Map<String, String> environment, Properties systemProperties) {
    for (String property : COMMAND_MODE_PROPERTIES) {
      if (isPropertyEnabled(args, environment, systemProperties, property)) {
        return true;
      }
    }
    return false;
  }

  static boolean isCommandMode(Environment environment) {
    for (String property : COMMAND_MODE_PROPERTIES) {
      String value = environment.getProperty(property);
      if (value != null && parseBoolean(value)) {
        return true;
      }
    }
    return false;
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
