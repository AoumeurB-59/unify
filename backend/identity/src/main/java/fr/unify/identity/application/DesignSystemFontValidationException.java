package fr.unify.identity.application;

import java.util.List;

/** Signale une demande d'import de police du design system aux champs invalides. */
public final class DesignSystemFontValidationException extends RuntimeException {

  private final List<DesignSystemFontFieldError> errors;

  public DesignSystemFontValidationException(List<DesignSystemFontFieldError> errors) {
    super("La requête contient des champs invalides.");
    this.errors = List.copyOf(errors);
  }

  public List<DesignSystemFontFieldError> errors() {
    return errors;
  }
}
