package fr.unify.shared.infrastructure.rest;

import java.util.List;

/**
 * Erreur d'API exposée avec un code stable ; les messages destinés à l'utilisateur sont localisés
 * côté client (français / arabe).
 */
public record ApiError(String code, String message, List<FieldError> details) {

  public ApiError {
    details = details == null ? List.of() : List.copyOf(details);
  }

  public static ApiError of(String code, String message) {
    return new ApiError(code, message, List.of());
  }

  /** Détail d'erreur portant sur un champ, avec un code stable. */
  public record FieldError(String field, String code) {}
}
