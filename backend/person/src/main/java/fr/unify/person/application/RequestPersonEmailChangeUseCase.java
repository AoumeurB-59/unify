package fr.unify.person.application;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonAnonymizedException;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.person.domain.PersonUpdate;
import fr.unify.shared.application.AuthorizationPort;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de changement de l'e-mail d'une Personne par l'Administrateur détenteur de {@code
 * person/person/UPDATE}. Une Personne dotée d'un Compte utilisateur suit le flux différé et vérifié
 * (demande en attente, jobs, audit canal {@code ADMINISTRATION}) ; une Personne sans Compte
 * utilisateur voit son adresse mise à jour directement avec audit {@code PERSON_UPDATED} ({@code
 * fields=email}) dans la même transaction, sans demande ni job. Une adresse égale à l'adresse
 * actuelle ne produit aucune écriture.
 */
public class RequestPersonEmailChangeUseCase {

  private final PersonRepository repository;
  private final AuthorizationPort authorization;
  private final CurrentActorPort currentActor;
  private final PersonUpdateAuditPort audit;
  private final PersonEmailAdministrationPort emailAdministration;
  private final LinkedEmailChangeCleanupPort pendingEmailChanges;

  public RequestPersonEmailChangeUseCase(
      PersonRepository repository,
      AuthorizationPort authorization,
      CurrentActorPort currentActor,
      PersonUpdateAuditPort audit,
      PersonEmailAdministrationPort emailAdministration,
      LinkedEmailChangeCleanupPort pendingEmailChanges) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentActor = Objects.requireNonNull(currentActor, "currentActor");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.emailAdministration = Objects.requireNonNull(emailAdministration, "emailAdministration");
    this.pendingEmailChanges = Objects.requireNonNull(pendingEmailChanges, "pendingEmailChanges");
  }

  @Transactional
  public PersonEmailChangeResult request(UUID id, RequestPersonEmailChange command) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(command, "command");
    authorization.require(PersonPermissions.UPDATE);
    Person person = repository.findById(id).orElseThrow(() -> new PersonNotFoundException(id));
    if (person.anonymized()) {
      throw new PersonAnonymizedException(id);
    }
    ValidatedEmailChange validated =
        emailAdministration.validateEmailChange(command.email(), command.language());
    if (emailAdministration.hasLinkedAccount(id)) {
      String actor = requireActor();
      Optional<PendingEmailChangeView> pending =
          emailAdministration.requestDeferredEmailChange(id, validated, actor);
      return pending
          .<PersonEmailChangeResult>map(PersonEmailChangeResult.Pending::new)
          .orElseGet(PersonEmailChangeResult.NoChange::new);
    }
    PersonUpdate update = person.changeEmail(validated.email());
    if (update.changedFields().isEmpty()) {
      return new PersonEmailChangeResult.Direct(person);
    }
    if (repository.existsByEmail(validated.email())
        || emailAdministration.isEmailTakenOutside(id, validated.email())) {
      throw new DuplicatePersonEmailException(validated.email());
    }
    pendingEmailChanges.removePendingEmailChange(id);
    Person saved = repository.save(update.person());
    audit.recordPersonUpdated(requireActor(), saved.id(), List.of("email"));
    return new PersonEmailChangeResult.Direct(saved);
  }

  private String requireActor() {
    return currentActor
        .currentActor()
        .orElseThrow(() -> new IllegalStateException("Aucun sujet authentifié"));
  }
}
