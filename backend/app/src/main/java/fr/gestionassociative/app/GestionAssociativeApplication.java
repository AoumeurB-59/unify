package fr.gestionassociative.app;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@OpenAPIDefinition(
    info =
        @Info(
            title = "API Gestion associative",
            version = "0.1.0",
            description =
                "Contrat de l'API REST versionnée du backend Gestion associative"
                    + " (préfixe /api/v1)."))
@SpringBootApplication(scanBasePackages = "fr.gestionassociative")
public class GestionAssociativeApplication {

  public static void main(String[] args) {
    SpringApplication.run(GestionAssociativeApplication.class, args);
  }
}
