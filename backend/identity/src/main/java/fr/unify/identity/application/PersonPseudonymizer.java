package fr.unify.identity.application;

import java.util.UUID;

/** Port de pseudonymisation d'une Personne pour le journal d'audit (ADR 0027, ADR 0030). */
@FunctionalInterface
public interface PersonPseudonymizer {

  /** Retourne l'identifiant pseudonymisé, stable pour une même Personne et une même clé. */
  String pseudonymize(UUID personId);
}
