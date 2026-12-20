package fr.unify.app;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@OpenAPIDefinition(
    info =
        @Info(
            title = "API Unify",
            version = "0.1.0",
            description =
                "Contrat de l'API REST versionnée du backend Unify"
                    + " (préfixe /api/v1)."))
@SpringBootApplication(scanBasePackages = "fr.unify")
public class UnifyApplication {

  public static void main(String[] args) {
    SpringApplication.run(UnifyApplication.class, args);
  }
}
