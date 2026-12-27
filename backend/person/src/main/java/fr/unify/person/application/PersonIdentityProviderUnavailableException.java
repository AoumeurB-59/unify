package fr.unify.person.application;

/**
 * Signale que le fournisseur d'identité est indisponible pendant une opération de changement
 * d'e-mail ; aucune modification n'a été enregistrée.
 */
public final class PersonIdentityProviderUnavailableException extends RuntimeException {

  public PersonIdentityProviderUnavailableException() {
    super("Le fournisseur d'identité est indisponible.");
  }
}
