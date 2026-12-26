package fr.unify.person.application;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonUpdate;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de changement de l'adresse e-mail d'une Personne dans le cadre de la confirmation
 * publique d'un changement d'e-mail vérifié (ADR 0040). L'adresse est validée et normalisée comme à
 * la création ; l'autorisation et la traçabilité d'audit sont portées par le contexte qui expose le
 * parcours. Une adresse identique n'écrit rien.
 */
public class ChangePersonEmailUseCase {

  private final PersonRepository repository;

  public ChangePersonEmailUseCase(PersonRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  @Transactional
  public PersonUpdate changeEmail(UUID id, String email) {
    Objects.requireNonNull(id, "id");
    Person person = repository.findById(id).orElseThrow(() -> new PersonNotFoundException(id));
    PersonUpdate update = person.changeEmail(email);
    if (update.changedFields().isEmpty()) {
      return update;
    }
    return new PersonUpdate(repository.save(update.person()), update.changedFields());
  }
}
