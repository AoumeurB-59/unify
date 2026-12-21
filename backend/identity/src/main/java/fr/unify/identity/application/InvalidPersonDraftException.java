package fr.unify.identity.application;

import java.util.List;
import java.util.Objects;

/**
 * Signale que les données de la Personne à provisionner ne respectent pas les règles de validation.
 */
public final class InvalidPersonDraftException extends RuntimeException {

  private final List<Violation> violations;

  public InvalidPersonDraftException(List<Violation> violations) {
    super("Données de la Personne invalides");
    this.violations = List.copyOf(Objects.requireNonNull(violations, "violations"));
  }

  public List<Violation> violations() {
    return violations;
  }

  /** Champ invalide, exposé avec un code stable. */
  public record Violation(String field, String code) {

    public Violation {
      Objects.requireNonNull(field, "field");
      Objects.requireNonNull(code, "code");
    }
  }
}
