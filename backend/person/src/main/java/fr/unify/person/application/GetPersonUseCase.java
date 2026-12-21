package fr.unify.person.application;

import fr.unify.person.domain.Person;
import java.util.Objects;
import java.util.UUID;

/** Cas d'usage de consultation d'une Personne par identifiant. */
public final class GetPersonUseCase {

  private final PersonRepository repository;

  public GetPersonUseCase(PersonRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  public Person get(UUID id) {
    Objects.requireNonNull(id, "id");
    return repository.findById(id).orElseThrow(() -> new PersonNotFoundException(id));
  }
}
