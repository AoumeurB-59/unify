package fr.unify.person.application;

import fr.unify.person.domain.PersonPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'annulation par l'Administrateur de la demande de changement d'e-mail en attente
 * d'une Personne : exige {@code person/person/UPDATE}, idempotent (`204`), audité
 * `PERSON_EMAIL_CHANGE_CANCELLED` avec l'acteur administrateur uniquement si une demande existait.
 */
public class CancelPersonEmailChangeUseCase {

  private final PersonRepository repository;
  private final AuthorizationPort authorization;
  private final CurrentActorPort currentActor;
  private final PersonEmailAdministrationPort emailAdministration;

  public CancelPersonEmailChangeUseCase(
      PersonRepository repository,
      AuthorizationPort authorization,
      CurrentActorPort currentActor,
      PersonEmailAdministrationPort emailAdministration) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentActor = Objects.requireNonNull(currentActor, "currentActor");
    this.emailAdministration = Objects.requireNonNull(emailAdministration, "emailAdministration");
  }

  @Transactional
  public void cancel(UUID id) {
    Objects.requireNonNull(id, "id");
    authorization.require(PersonPermissions.UPDATE);
    repository.findById(id).orElseThrow(() -> new PersonNotFoundException(id));
    String actor =
        currentActor
            .currentActor()
            .orElseThrow(() -> new IllegalStateException("Aucun sujet authentifié"));
    emailAdministration.cancelPendingEmailChange(id, actor);
  }
}
