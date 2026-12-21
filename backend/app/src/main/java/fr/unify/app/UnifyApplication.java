package fr.unify.app;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.ConfigurableApplicationContext;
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

  public static void main(String[] args) {
    boolean bootstrapMode =
        isBootstrapMode(
            args,
            System.getenv("UNIFY_BOOTSTRAP_ENABLED"),
            System.getProperty("unify.bootstrap.enabled"));
    SpringApplication application = new SpringApplication(UnifyApplication.class);
    if (bootstrapMode) {
      application.setWebApplicationType(WebApplicationType.NONE);
    }
    ConfigurableApplicationContext context = application.run(args);
    if (bootstrapMode) {
      context.close();
    }
  }

  /**
   * Détecte le mode commande d'amorçage (ADR 0032) afin de ne pas démarrer de serveur HTTP : la
   * commande s'exécute puis le processus se termine.
   */
  static boolean isBootstrapMode(String[] args, String environmentValue, String systemProperty) {
    if (args != null) {
      for (String arg : args) {
        if ("--unify.bootstrap.enabled".equals(arg)) {
          return true;
        }
        if (arg != null && arg.startsWith("--unify.bootstrap.enabled=")) {
          return Boolean.parseBoolean(arg.substring("--unify.bootstrap.enabled=".length()).trim());
        }
      }
    }
    return Boolean.parseBoolean(environmentValue) || Boolean.parseBoolean(systemProperty);
  }
}
