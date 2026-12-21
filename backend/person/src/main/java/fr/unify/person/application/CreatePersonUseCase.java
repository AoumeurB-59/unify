package fr.unify.person.application;

import fr.unify.person.domain.Person;
import java.util.Objects;

/** Cas d'usage de création d'une Personne. */
public final class CreatePersonUseCase {

  private final PersonRepository repository;

  public CreatePersonUseCase(PersonRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  public Person create(NewPerson command) {
    Objects.requireNonNull(command, "command");
    Person person =
        Person.create(
            command.lastName(),
            command.firstName(),
            command.birthDate(),
            command.email(),
            command.phone());
    if (repository.existsByEmail(person.email())) {
      throw new DuplicatePersonEmailException(person.email());
    }
    return repository.save(person);
  }
}
