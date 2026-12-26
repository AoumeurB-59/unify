package fr.unify.identity.domain;

import java.util.Objects;

/** Erreur de validation d'un champ d'une demande de changement d'e-mail. */
public record EmailChangeRequestFieldError(String field, String code) {

  public static final String REQUIRED = "REQUIRED";
  public static final String TOO_LONG = "TOO_LONG";
  public static final String INVALID_EMAIL = "INVALID_EMAIL";
  public static final String INVALID_LANGUAGE = "INVALID_LANGUAGE";

  public EmailChangeRequestFieldError {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(code, "code");
  }
}
