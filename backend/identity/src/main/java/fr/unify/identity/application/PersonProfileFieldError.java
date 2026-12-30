package fr.unify.identity.application;

import java.util.Objects;

/** Erreur de validation d'un champ du profil, exposée avec un code stable. */
public record PersonProfileFieldError(String field, String code) {

  public static final String REQUIRED = "REQUIRED";
  public static final String TOO_LONG = "TOO_LONG";
  public static final String INVALID_PHONE = "INVALID_PHONE";
  public static final String INVALID_BIRTH_DATE = "INVALID_BIRTH_DATE";

  public PersonProfileFieldError {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(code, "code");
  }
}
