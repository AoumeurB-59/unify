package fr.unify.person.application;

import java.util.UUID;

/**
 * Port sortant d'anonymisation de l'identité d'un éventuel Compte utilisateur rattaché à une
 * Personne, afin qu'aucune donnée personnelle d'origine ne subsiste dans le fournisseur d'identité.
 */
public interface LinkedAccountAnonymizationPort {

  /**
   * Remplace dans le fournisseur d'identité l'identité personnelle (nom d'utilisateur, e-mail, nom,
   * prénom) de l'éventuel Compte utilisateur rattaché à la Personne par les valeurs anonymes
   * fournies. Sans effet si la Personne n'a pas de Compte utilisateur.
   */
  void anonymizeLinkedAccount(UUID personId, String anonymousEmail, String anonymousName);
}
