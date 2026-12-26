package fr.unify.person.application;

import java.util.List;
import java.util.UUID;

/** Port sortant de traçage de la modification d'une Personne dans le journal d'audit. */
public interface PersonUpdateAuditPort {

  /**
   * Trace la modification effective d'une Personne, identifiée par son UUID brut, avec la liste
   * stable des seuls noms de champs modifiés (jamais les valeurs).
   */
  void recordPersonUpdated(String actor, UUID personId, List<String> changedFields);
}
