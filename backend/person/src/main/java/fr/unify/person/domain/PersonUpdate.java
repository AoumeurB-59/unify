package fr.unify.person.domain;

import java.util.List;
import java.util.Objects;

/**
 * Résultat d'une modification des champs éditables d'une Personne : la Personne après modification
 * et la liste stable des noms des champs effectivement modifiés (vide si aucun changement).
 */
public record PersonUpdate(Person person, List<String> changedFields) {

  public PersonUpdate {
    Objects.requireNonNull(person, "person");
    changedFields = List.copyOf(changedFields);
  }
}
