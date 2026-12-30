package fr.unify.person.domain;

import java.util.Objects;

/**
 * Erreur de validation d'un champ, exposée avec un code stable ; les messages sont localisés côté
 * client.
 */
public record PersonFieldError(String field, String code) {

  public static final String REQUIRED = "REQUIRED";
  public static final String TOO_LONG = "TOO_LONG";
  public static final String INVALID_EMAIL = "INVALID_EMAIL";
  public static final String INVALID_PHONE = "INVALID_PHONE";
  public static final String INVALID_BIRTH_DATE = "INVALID_BIRTH_DATE";
  public static final String OUT_OF_RANGE = "OUT_OF_RANGE";

  public PersonFieldError {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(code, "code");
  }
}
