package fr.unify.person.application;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.person.domain.PersonUpdate;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de modification des seuls champs éditables (nom, prénom, date de naissance,
 * téléphone) d'une Personne par un détenteur de la permission {@code person/person/UPDATE}. Une
 * modification sans changement réel renvoie le résultat sans écriture ni entrée d'audit ; une
 * modification effective écrit une entrée {@code PERSON_UPDATED} dans la même transaction, avec les
 * seuls noms des champs modifiés. Une Personne anonymisée ne peut plus être modifiée.
 */
public class UpdatePersonUseCase {

  private final PersonRepository repository;
  private final AuthorizationPort authorization;
  private final CurrentActorPort currentActor;
  private final PersonUpdateAuditPort audit;

  public UpdatePersonUseCase(
      PersonRepository repository,
      AuthorizationPort authorization,
      CurrentActorPort currentActor,
      PersonUpdateAuditPort audit) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentActor = Objects.requireNonNull(currentActor, "currentActor");
    this.audit = Objects.requireNonNull(audit, "audit");
  }

  @Transactional
  public PersonUpdate update(UUID id, UpdatePerson command) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(command, "command");
    authorization.require(PersonPermissions.UPDATE);
    Person person = repository.findById(id).orElseThrow(() -> new PersonNotFoundException(id));
    PersonUpdate update =
        person.update(
            command.lastName(), command.firstName(), command.birthDate(), command.phone());
    if (update.changedFields().isEmpty()) {
      return update;
    }
    String actor =
        currentActor
            .currentActor()
            .orElseThrow(() -> new IllegalStateException("Aucun sujet authentifié"));
    Person saved = repository.save(update.person());
    audit.recordPersonUpdated(actor, saved.id(), update.changedFields());
    return new PersonUpdate(saved, update.changedFields());
  }
}
