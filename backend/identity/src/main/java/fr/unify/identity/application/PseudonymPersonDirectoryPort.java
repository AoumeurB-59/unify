package fr.unify.identity.application;

import java.util.Collection;
import java.util.Map;

/** Port sortant de résolution des Personnes à partir de leur identifiant pseudonymisé. */
public interface PseudonymPersonDirectoryPort {

  /**
   * Retourne les Personnes résumées correspondant aux pseudonymes fournis, indexées par pseudonyme.
   * Les pseudonymes inconnus sont absents de la map retournée.
   */
  Map<String, PersonSummary> findByPseudonyms(Collection<String> pseudonyms);
}
