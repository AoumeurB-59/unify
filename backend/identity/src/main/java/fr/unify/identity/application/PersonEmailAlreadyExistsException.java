package fr.unify.identity.application;

/**
 * Signale qu'une adresse e-mail demandée est déjà utilisée par une autre Personne, détenue par un
 * utilisateur Keycloak non rattaché au compte ou ciblée par une autre demande en attente.
 */
public final class PersonEmailAlreadyExistsException extends RuntimeException {

  public PersonEmailAlreadyExistsException() {
    super("L'adresse e-mail demandée est déjà utilisée.");
  }
}
