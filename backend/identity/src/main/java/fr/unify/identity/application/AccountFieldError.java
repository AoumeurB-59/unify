package fr.unify.identity.application;

import java.util.Objects;

/** Erreur de validation d'un champ d'une opération de gestion de Compte utilisateur. */
public record AccountFieldError(String field, String code) {

  public AccountFieldError {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(code, "code");
  }
}
