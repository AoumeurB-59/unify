package fr.unify.identity.application;

import java.util.Objects;

/** Erreur de validation d'un champ du profil, exposée avec un code stable. */
public record PersonProfileFieldError(String field, String code) {

  public static final String REQUIRED = "REQUIRED";
  public static final String TOO_LONG = "TOO_LONG";

  public PersonProfileFieldError {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(code, "code");
  }
}
