package fr.gestionassociative.shared.infrastructure.rest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Socle", description = "Endpoints techniques du socle (santé, disponibilité).")
@RestController
public class HealthController {

  @Operation(
      operationId = "getHealth",
      summary = "État de santé de l'API",
      description =
          "Retourne `UP` lorsque l'API est opérationnelle. Endpoint public, sans authentification.")
  @GetMapping("/api/v1/health")
  public HealthResponse health() {
    return new HealthResponse("UP");
  }
}
