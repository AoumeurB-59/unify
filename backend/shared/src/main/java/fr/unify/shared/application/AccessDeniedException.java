package fr.unify.shared.application;

/** Signale qu'un utilisateur authentifié ne dispose pas de la permission requise (403). */
public final class AccessDeniedException extends RuntimeException {

  public AccessDeniedException(String message) {
    super(message);
  }
}
