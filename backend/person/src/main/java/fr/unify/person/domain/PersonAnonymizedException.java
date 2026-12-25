package fr.unify.person.domain;

import java.util.UUID;

/**
 * Signale qu'une opération de modification vise une Personne anonymisée, dont les données ne
 * peuvent plus être réécrites (anonymisation irréversible, ADR 0027).
 */
public final class PersonAnonymizedException extends RuntimeException {

  private final UUID personId;

  public PersonAnonymizedException(UUID personId) {
    super("La Personne " + personId + " est anonymisée et ne peut plus être modifiée");
    this.personId = personId;
  }

  public UUID personId() {
    return personId;
  }
}
