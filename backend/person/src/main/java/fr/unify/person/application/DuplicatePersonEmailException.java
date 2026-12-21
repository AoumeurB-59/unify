package fr.unify.person.application;

/** Signale qu'une Personne avec le même e-mail (normalisé) existe déjà. */
public final class DuplicatePersonEmailException extends RuntimeException {

  public DuplicatePersonEmailException(String email) {
    super("Une Personne avec l'e-mail " + email + " existe déjà");
  }
}
