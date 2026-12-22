package fr.unify.shared.application;

import java.util.Map;

/**
 * Événement de domaine à publier via le port sortant {@link DomainEventPublisher} (ADR 0036).
 * L'identifiant d'idempotence protège la mise en file contre les doublons.
 */
public record DomainEvent(String type, String idempotencyKey, Map<String, String> payload) {

  public DomainEvent {
    requireNonBlank(type, "type");
    requireNonBlank(idempotencyKey, "idempotencyKey");
    payload = payload == null ? Map.of() : Map.copyOf(payload);
  }

  /** Crée un événement sans charge utile. */
  public static DomainEvent of(String type, String idempotencyKey) {
    return new DomainEvent(type, idempotencyKey, Map.of());
  }

  private static void requireNonBlank(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Le champ " + name + " ne peut pas être vide");
    }
  }
}
