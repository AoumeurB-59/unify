package fr.unify.person.application;

import java.util.UUID;

/** Port sortant de traçage des actions RGPD portant sur une Personne dans le journal d'audit. */
public interface PersonAuditPort {

  /** Trace l'anonymisation irréversible de la Personne, identifiée par son UUID brut. */
  void recordPersonAnonymized(String actor, UUID personId);
}
