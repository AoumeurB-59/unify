package fr.unify.worker.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Demande de changement d'e-mail en attente lue par le worker (ADR 0040). Seule l'empreinte SHA-256
 * du jeton est conservée ; le jeton lui-même est transmis uniquement dans l'e-mail.
 */
public record EmailChangeRequest(
    UUID id,
    UUID personId,
    String newEmail,
    EmailChangeLanguage language,
    Instant expiresAt,
    String tokenHash) {

  public EmailChangeRequest {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(personId, "personId");
    Objects.requireNonNull(newEmail, "newEmail");
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }

  public boolean isExpiredAt(Instant now) {
    Objects.requireNonNull(now, "now");
    return !expiresAt.isAfter(now);
  }
}
