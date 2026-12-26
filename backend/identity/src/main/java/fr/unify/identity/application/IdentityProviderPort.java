package fr.unify.identity.application;

import java.util.Optional;

/**
 * Port sortant vers le fournisseur d'identité (Keycloak, API Admin — ADR 0034). Permet de créer un
 * utilisateur sans mot de passe codé en dur, d'envoyer un lien d'action à usage unique, de
 * désactiver ou réactiver un utilisateur, de révoquer les sessions actives et d'imposer
 * l'enrôlement MFA TOTP selon ses Profils.
 */
public interface IdentityProviderPort {

  /** Révoque toutes les sessions actives du sujet Keycloak donné (déconnexion à distance). */
  void revokeSessions(String subject);

  /**
   * Désactive l'utilisateur dans Keycloak (connexion et rafraîchissement refusés) et révoque ses
   * sessions actives.
   */
  void disableUser(String subject);

  /** Réactive l'utilisateur dans Keycloak afin de rétablir sa connexion. */
  void enableUser(String subject);

  /**
   * Supprime définitivement l'utilisateur dans Keycloak : son authentification et ses sessions ne
   * sont plus possibles. Un utilisateur déjà absent est considéré comme supprimé.
   */
  void deleteUser(String subject);

  /**
   * Remplace l'identité personnelle (nom d'utilisateur, e-mail, nom, prénom) de l'utilisateur
   * Keycloak par des valeurs anonymes non réidentifiables. Un utilisateur déjà absent est laissé
   * sans effet.
   */
  void anonymizeUser(String subject, IdentityProviderUser anonymousIdentity);

  /** Exige l'enrôlement MFA TOTP du sujet Keycloak donné à sa prochaine connexion. */
  void requireMfa(String subject);

  /**
   * Retourne le sujet Keycloak de l'utilisateur portant exactement cet e-mail, s'il existe déjà.
   */
  Optional<String> findUserByEmail(String email);

  /**
   * Crée un utilisateur Keycloak sans mot de passe, avec les actions requises de définition du mot
   * de passe et de vérification de l'e-mail, et retourne son sujet {@code sub}.
   */
  String createUser(IdentityProviderUser user);

  /**
   * Déclenche l'envoi par Keycloak de l'e-mail d'action à usage unique permettant de définir le mot
   * de passe et de vérifier l'e-mail du sujet donné.
   */
  void sendActivationEmail(String subject);

  /**
   * Synchronise l'identité de connexion de l'utilisateur Keycloak après confirmation d'un
   * changement d'e-mail : {@code email} et {@code username} prennent la nouvelle adresse et {@code
   * emailVerified} passe à {@code true}, sans modifier l'état activé/désactivé ni les actions
   * requises de l'utilisateur.
   */
  void updateLoginEmail(String subject, String email);
}
