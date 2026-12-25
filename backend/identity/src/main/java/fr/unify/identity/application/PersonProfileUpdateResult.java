package fr.unify.identity.application;

import java.util.List;
import java.util.Objects;

/** Résultat d'une modification self-service : la Personne actualisée et les champs modifiés. */
public record PersonProfileUpdateResult(PersonSummary person, List<String> changedFields) {

  public PersonProfileUpdateResult {
    Objects.requireNonNull(person, "person");
    changedFields = List.copyOf(changedFields);
  }
}
