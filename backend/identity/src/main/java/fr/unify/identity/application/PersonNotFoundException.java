package fr.unify.identity.application;

import java.util.UUID;

/** Signale qu'aucune Personne ne correspond à l'identifiant demandé. */
public final class PersonNotFoundException extends RuntimeException {

  public PersonNotFoundException(UUID personId) {
    super("Aucune Personne pour l'identifiant : " + personId);
  }
}
