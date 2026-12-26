package fr.unify.shared.application;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Fabrique des événements de domaine du changement d'e-mail (ADR 0040). La charge utile ne contient
 * que l'identifiant de la demande en attente : ni adresse e-mail, ni jeton. La clé d'idempotence
 * est liée à cet identifiant pour chaque type de job.
 */
public final class EmailChangeJobs {

  /** Clé de la charge utile portant l'identifiant UUID de la demande en attente. */
  public static final String REQUEST_ID = "requestId";

  private EmailChangeJobs() {}

  public static DomainEvent verification(UUID requestId) {
    return event(EmailChangeJobType.EMAIL_CHANGE_VERIFICATION, requestId);
  }

  public static DomainEvent notification(UUID requestId) {
    return event(EmailChangeJobType.EMAIL_CHANGE_NOTIFICATION, requestId);
  }

  private static DomainEvent event(EmailChangeJobType type, UUID requestId) {
    Objects.requireNonNull(requestId, "requestId");
    String id = requestId.toString();
    return new DomainEvent(type.name(), id, Map.of(REQUEST_ID, id));
  }
}
