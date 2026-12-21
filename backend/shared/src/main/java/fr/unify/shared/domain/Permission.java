package fr.unify.shared.domain;

import java.util.Objects;

/**
 * Permission du catalogue (ADR 0021) : un module, une fonctionnalité et une action. Chaque module
 * métier déclare ses propres permissions dans son domaine ; une permission est bornée au module qui
 * la porte.
 */
public record Permission(String module, String feature, PermissionAction action) {

  public Permission {
    Objects.requireNonNull(module, "module");
    Objects.requireNonNull(feature, "feature");
    Objects.requireNonNull(action, "action");
    if (module.isBlank()) {
      throw new IllegalArgumentException("Le module d'une permission ne peut pas être vide");
    }
    if (feature.isBlank()) {
      throw new IllegalArgumentException(
          "La fonctionnalité d'une permission ne peut pas être vide");
    }
  }

  /** Libellé technique canonique {@code module/feature/ACTION}. */
  public String label() {
    return module + "/" + feature + "/" + action;
  }
}
