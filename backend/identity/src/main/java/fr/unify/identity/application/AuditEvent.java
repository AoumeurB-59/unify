package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Action sensible à consigner dans le journal d'audit. La Personne est désignée par son identifiant
 * brut ; le cas d'usage d'enregistrement la pseudonymise avant persistance (ADR 0027, ADR 0030).
 * {@code occurredAt} permet de conserver l'heure réelle de l'événement source (ex. événement
 * Keycloak) ; {@code null} utilise l'horloge du journal.
 */
public record AuditEvent(
    String actor,
    AuditEventType eventType,
    UUID personId,
    Map<String, String> details,
    Instant occurredAt) {

  public AuditEvent {
    Objects.requireNonNull(actor, "actor");
    if (actor.isBlank()) {
      throw new IllegalArgumentException("L'acteur d'un événement d'audit ne peut pas être vide");
    }
    Objects.requireNonNull(eventType, "eventType");
    Objects.requireNonNull(details, "details");
    details = Collections.unmodifiableMap(new TreeMap<>(details));
  }

  public AuditEvent(
      String actor, AuditEventType eventType, UUID personId, Map<String, String> details) {
    this(actor, eventType, personId, details, null);
  }
}
