package fr.unify.person.application;

import java.util.UUID;

/** Signale qu'aucune Personne ne porte l'identifiant demandé. */
public final class PersonNotFoundException extends RuntimeException {

  public PersonNotFoundException(UUID id) {
    super("Personne introuvable : " + id);
  }
}
