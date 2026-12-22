package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.RecordAuthenticationEventUseCase;
import io.swagger.v3.oas.annotations.Hidden;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint interne d'ingestion des événements d'authentification Keycloak (ADR 0034). Il est
 * protégé par un secret de service hors code source, jamais par un jeton utilisateur.
 */
@Hidden
@RestController
@RequestMapping("/api/v1/internal/auth-events")
public class AuthenticationEventController {

  private final RecordAuthenticationEventUseCase recordAuthenticationEvent;

  public AuthenticationEventController(RecordAuthenticationEventUseCase recordAuthenticationEvent) {
    this.recordAuthenticationEvent =
        Objects.requireNonNull(recordAuthenticationEvent, "recordAuthenticationEvent");
  }

  @PostMapping
  public ResponseEntity<Void> record(@RequestBody AuthenticationEventRequest request) {
    recordAuthenticationEvent.record(request.toEvent());
    return ResponseEntity.accepted().build();
  }
}
