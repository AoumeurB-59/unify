package fr.unify.person.application;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'anonymisation irréversible d'une Personne sur demande RGPD (ADR 0027, ticket 11),
 * réservé aux détenteurs de la permission {@code person/person/DELETE}. L'identité civile et les
 * coordonnées sont remplacées par des valeurs neutres sans conserver aucune valeur d'origine ;
 * l'identité d'un éventuel Compte utilisateur rattaché est également anonymisée dans le fournisseur
 * d'identité afin qu'aucune réidentification ne soit possible. L'identifiant stable est conservé
 * pour que le journal d'audit (identifiant pseudonymisé) et les rattachements restent lisibles.
 * L'action est tracée dans le journal d'audit.
 */
public class AnonymizePersonUseCase {

  private final PersonRepository repository;
  private final AuthorizationPort authorization;
  private final CurrentActorPort currentActor;
  private final LinkedAccountAnonymizationPort linkedAccounts;
  private final LinkedEmailChangeCleanupPort linkedEmailChanges;
  private final PersonAuditPort audit;

  public AnonymizePersonUseCase(
      PersonRepository repository,
      AuthorizationPort authorization,
      CurrentActorPort currentActor,
      LinkedAccountAnonymizationPort linkedAccounts,
      LinkedEmailChangeCleanupPort linkedEmailChanges,
      PersonAuditPort audit) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentActor = Objects.requireNonNull(currentActor, "currentActor");
    this.linkedAccounts = Objects.requireNonNull(linkedAccounts, "linkedAccounts");
    this.linkedEmailChanges = Objects.requireNonNull(linkedEmailChanges, "linkedEmailChanges");
    this.audit = Objects.requireNonNull(audit, "audit");
  }

  @Transactional
  public Person anonymize(UUID id) {
    Objects.requireNonNull(id, "id");
    authorization.require(PersonPermissions.DELETE);
    Person person = repository.findById(id).orElseThrow(() -> new PersonNotFoundException(id));
    String actor =
        currentActor
            .currentActor()
            .orElseThrow(() -> new IllegalStateException("Aucun sujet authentifié"));
    Person anonymized = person.anonymize();
    linkedAccounts.anonymizeLinkedAccount(
        anonymized.id(), anonymized.email(), anonymized.firstName());
    linkedEmailChanges.removePendingEmailChange(anonymized.id());
    Person saved = repository.save(anonymized);
    audit.recordPersonAnonymized(actor, saved.id());
    return saved;
  }
}
