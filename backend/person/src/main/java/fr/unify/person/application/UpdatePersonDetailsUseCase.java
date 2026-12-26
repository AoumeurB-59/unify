package fr.unify.person.application;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonUpdate;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de modification des seuls champs éditables d'une Personne (nom, prénom, date de
 * naissance, téléphone) pour la personne elle-même ; l'autorisation et la traçabilité d'audit sont
 * portées par le contexte qui expose le parcours self-service. Une modification sans changement
 * réel n'écrit rien.
 */
public class UpdatePersonDetailsUseCase {

  private final PersonRepository repository;

  public UpdatePersonDetailsUseCase(PersonRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  @Transactional
  public PersonUpdate update(UUID id, UpdatePerson command) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(command, "command");
    Person person = repository.findById(id).orElseThrow(() -> new PersonNotFoundException(id));
    PersonUpdate update =
        person.update(
            command.lastName(), command.firstName(), command.birthDate(), command.phone());
    if (update.changedFields().isEmpty()) {
      return update;
    }
    return new PersonUpdate(repository.save(update.person()), update.changedFields());
  }
}
