package fr.unify.person.application;

import java.time.Instant;
import java.util.Objects;

/** Adresse e-mail en attente de vérification d'une Personne et son échéance. */
public record PendingEmailChangeView(String pendingEmail, Instant pendingEmailExpiresAt) {

  public PendingEmailChangeView {
    Objects.requireNonNull(pendingEmail, "pendingEmail");
    Objects.requireNonNull(pendingEmailExpiresAt, "pendingEmailExpiresAt");
  }
}
