package fr.unify.identity.application;

import java.time.Instant;
import java.util.Objects;

/** Adresse e-mail cible d'une demande en attente et son échéance de vérification. */
public record PendingEmailChange(String pendingEmail, Instant pendingEmailExpiresAt) {

  public PendingEmailChange {
    Objects.requireNonNull(pendingEmail, "pendingEmail");
    Objects.requireNonNull(pendingEmailExpiresAt, "pendingEmailExpiresAt");
  }
}
