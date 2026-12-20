package fr.unify.identity.application;

/**
 * Port sortant vers le fournisseur d'identité (Keycloak, API Admin — ADR 0034). Permet de révoquer
 * les sessions actives d'un utilisateur et d'imposer l'enrôlement MFA TOTP selon ses Profils.
 */
public interface IdentityProviderPort {

  /** Révoque toutes les sessions actives du sujet Keycloak donné (déconnexion à distance). */
  void revokeSessions(String subject);

  /** Exige l'enrôlement MFA TOTP du sujet Keycloak donné à sa prochaine connexion. */
  void requireMfa(String subject);
}
