package fr.unify.identity.application;

/**
 * Signale que la Personne cible a été irréversiblement anonymisée et ne peut plus être modifiée.
 */
public final class PersonProfileAnonymizedException extends RuntimeException {

  public PersonProfileAnonymizedException() {
    super("La Personne anonymisée ne peut plus être modifiée");
  }
}
