package fr.unify.identity.application;

/** Signale que le sujet Keycloak est déjà lié à un autre Compte utilisateur. */
public final class AccountSubjectConflictException extends RuntimeException {

  public AccountSubjectConflictException(String subject) {
    super("Le sujet Keycloak est déjà lié à un Compte utilisateur : " + subject);
  }
}
