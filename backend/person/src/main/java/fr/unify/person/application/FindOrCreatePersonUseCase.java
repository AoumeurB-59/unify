package fr.unify.person.application;

import fr.unify.person.domain.Person;
import java.util.Objects;

/**
 * Provisionnement système d'une Personne : valide et normalise les données, réutilise la Personne
 * existante portant le même e-mail normalisé, sinon la crée.
 */
public final class FindOrCreatePersonUseCase {

  private final PersonRepository repository;

  public FindOrCreatePersonUseCase(PersonRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  public Person findOrCreate(NewPerson command) {
    Objects.requireNonNull(command, "command");
    Person candidate =
        Person.create(
            command.lastName(),
            command.firstName(),
            command.birthDate(),
            command.email(),
            command.phone());
    return repository.findByEmail(candidate.email()).orElseGet(() -> repository.save(candidate));
  }
}
