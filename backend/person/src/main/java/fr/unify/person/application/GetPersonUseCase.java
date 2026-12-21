package fr.unify.person.application;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;
import java.util.UUID;

/** Cas d'usage de consultation d'une Personne par identifiant. */
public final class GetPersonUseCase {

  private final PersonRepository repository;
  private final AuthorizationPort authorization;

  public GetPersonUseCase(PersonRepository repository, AuthorizationPort authorization) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  public Person get(UUID id) {
    Objects.requireNonNull(id, "id");
    authorization.require(PersonPermissions.READ);
    return repository.findById(id).orElseThrow(() -> new PersonNotFoundException(id));
  }
}
