package fr.unify.person.application;

import java.util.Objects;

/** Cible validée et normalisée d'un changement d'e-mail : adresse et langue des e-mails. */
public record ValidatedEmailChange(String email, String language) {

  public ValidatedEmailChange {
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(language, "language");
  }
}
