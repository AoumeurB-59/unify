package fr.unify.identity.application;

import java.util.UUID;

/**
 * Port sortant de modification des champs éditables (nom, prénom, date de naissance, téléphone) de
 * la Personne rattachée au Compte utilisateur courant.
 */
public interface PersonProfileUpdatePort {

  /**
   * Modifie les champs éditables de la Personne identifiée, sans jamais toucher à ses autres
   * attributs. Retourne la Personne actualisée et les noms des champs effectivement modifiés.
   */
  PersonProfileUpdateResult update(UUID personId, PersonProfileUpdate update);
}
