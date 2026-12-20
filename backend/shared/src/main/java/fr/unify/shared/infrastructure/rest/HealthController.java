package fr.unify.shared.infrastructure.rest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Socle", description = "Endpoints techniques du socle (santé, disponibilité).")
@RestController
public class HealthController {

  private static final Logger LOGGER = LoggerFactory.getLogger(HealthController.class);

  @Operation(
      operationId = "getHealth",
      summary = "État de santé de l'API",
      description =
          "Retourne `UP` lorsque l'API est opérationnelle. Endpoint public, sans authentification.")
  @SecurityRequirements
  @GetMapping("/api/v1/health")
  public HealthResponse health() {
    LOGGER.info("Health check requested");
    return new HealthResponse("UP");
  }
}
