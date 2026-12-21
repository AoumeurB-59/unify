package fr.unify.person.application;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;

/** Cas d'usage de création d'une Personne. */
public final class CreatePersonUseCase {

  private final PersonRepository repository;
  private final AuthorizationPort authorization;

  public CreatePersonUseCase(PersonRepository repository, AuthorizationPort authorization) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  public Person create(NewPerson command) {
    Objects.requireNonNull(command, "command");
    authorization.require(PersonPermissions.CREATE);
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
