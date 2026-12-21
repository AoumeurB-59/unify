package fr.unify.identity.application;

/**
 * Signale que le fournisseur d'identité (API Admin Keycloak) est indisponible ou a répondu en
 * erreur ; l'application n'a alors laissé aucun compte incohérent en base.
 */
public final class IdentityProviderException extends IllegalStateException {

  public IdentityProviderException(String message) {
    super(message);
  }

  public IdentityProviderException(String message, Throwable cause) {
    super(message, cause);
  }
}
