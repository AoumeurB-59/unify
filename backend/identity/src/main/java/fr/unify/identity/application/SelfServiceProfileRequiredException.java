package fr.unify.identity.application;

/**
 * Signale la tentative de retrait du Profil self-service « Élève / Adhérent », qui est toujours
 * attribué à tout Compte utilisateur (ADR 0021).
 */
public final class SelfServiceProfileRequiredException extends RuntimeException {

  public SelfServiceProfileRequiredException() {
    super("Le Profil « Élève / Adhérent » ne peut pas être retiré d'un Compte utilisateur");
  }
}
