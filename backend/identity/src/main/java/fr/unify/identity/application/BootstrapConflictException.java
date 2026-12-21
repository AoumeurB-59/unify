package fr.unify.identity.application;

/**
 * Signale qu'un amorçage ne peut pas se poursuivre sans créer un doublon ou un compte incohérent.
 */
public final class BootstrapConflictException extends RuntimeException {

  public BootstrapConflictException(String message) {
    super(message);
  }
}
