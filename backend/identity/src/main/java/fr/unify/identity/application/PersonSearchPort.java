package fr.unify.identity.application;

import java.util.List;

/**
 * Port sortant de recherche de Personnes par nom, prénom ou identifiant UUID, utilisé notamment
 * pour filtrer le journal d'audit par acteur ou cible.
 */
public interface PersonSearchPort {

  /**
   * Retourne les Personnes dont le nom, le prénom, le nom complet (dans un ordre quelconque) ou
   * l'identifiant UUID correspondent au terme fourni.
   */
  List<PersonSummary> search(String query);
}
