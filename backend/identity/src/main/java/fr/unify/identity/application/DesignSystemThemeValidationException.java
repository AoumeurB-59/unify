package fr.unify.identity.application;

import java.util.List;

/** Signale une demande d'import d'un thème du design system aux champs invalides. */
public final class DesignSystemThemeValidationException extends RuntimeException {

  private final List<DesignSystemThemeFieldError> errors;

  public DesignSystemThemeValidationException(List<DesignSystemThemeFieldError> errors) {
    super("La requête contient des champs invalides.");
    this.errors = List.copyOf(errors);
  }

  public List<DesignSystemThemeFieldError> errors() {
    return errors;
  }
}
