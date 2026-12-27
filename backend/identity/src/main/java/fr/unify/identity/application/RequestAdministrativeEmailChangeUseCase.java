package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.DomainEventPublisher;
import fr.unify.shared.application.EmailChangeJobs;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'administration de demande de changement d'e-mail (ADR 0040) : un détenteur de la
 * permission {@code person/person/UPDATE} cible une Personne, y compris si son Compte utilisateur
 * est désactivé ou son invitation encore en attente. Une adresse égale à l'adresse actuelle est un
 * no-op (`204`) sans écriture ni audit. Une adresse différente valide crée ou remplace la demande
 * en attente avec le canal `ADMINISTRATION`, publie les deux jobs dans l'outbox et écrit
 * `PERSON_EMAIL_CHANGE_REQUESTED` uniquement lors de la création ou d'un changement d'adresse
 * cible, dans la même transaction.
 */
public class RequestAdministrativeEmailChangeUseCase {

  private final UserAccountRepository accounts;
  private final PersonEmailDirectoryPort personEmails;
  private final IdentityProviderPort identityProvider;
  private final EmailChangeRequestRepository requests;
  private final AuditLogRecorder auditLog;
  private final DomainEventPublisher events;
  private final Clock clock;

  public RequestAdministrativeEmailChangeUseCase(
      UserAccountRepository accounts,
      PersonEmailDirectoryPort personEmails,
      IdentityProviderPort identityProvider,
      EmailChangeRequestRepository requests,
      AuditLogRecorder auditLog,
      DomainEventPublisher events,
      Clock clock) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.personEmails = Objects.requireNonNull(personEmails, "personEmails");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Transactional
  public Optional<PendingEmailChange> request(
      UUID personId, String email, String language, String actor) {
    Objects.requireNonNull(personId, "personId");
    Objects.requireNonNull(actor, "actor");
    PersonEmailInfo person =
        personEmails
            .findByPersonId(personId)
            .orElseThrow(() -> new PersonNotFoundException(personId));
    if (person.anonymized()) {
      throw new PersonProfileAnonymizedException();
    }
    // PostgreSQL stocke les horodatages à la microseconde près : tronquer pour que l'échéance
    // renvoyée par la réponse `202` corresponde exactement à celle relue ensuite.
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    EmailChangeRequest candidate =
        EmailChangeRequest.create(
            personId, email, language, actor, EmailChangeChannel.ADMINISTRATION, now);
    UserAccount account =
        accounts.findByPersonId(personId).orElseThrow(() -> new AccountNotFoundException(personId));
    if (candidate.newEmail().equals(person.email())) {
      return Optional.empty();
    }
    requests.deleteExpired(now);
    if (personEmails.existsByEmailOtherThan(candidate.newEmail(), personId)) {
      throw new PersonEmailAlreadyExistsException();
    }
    boolean heldByAnotherKeycloakUser =
        identityProvider
            .findUserByEmail(candidate.newEmail())
            .filter(existingSubject -> !existingSubject.equals(account.subject()))
            .isPresent();
    if (heldByAnotherKeycloakUser) {
      throw new PersonEmailAlreadyExistsException();
    }
    boolean targetedByAnotherPerson =
        requests.findByNewEmail(candidate.newEmail()).stream()
            .anyMatch(request -> !request.personId().equals(personId));
    if (targetedByAnotherPerson) {
      throw new PersonEmailAlreadyExistsException();
    }
    Optional<EmailChangeRequest> existing = requests.findByPersonId(personId);
    boolean targetChanged =
        existing.isEmpty() || !existing.get().newEmail().equals(candidate.newEmail());
    if (existing.isPresent()) {
      requests.deleteByPersonId(personId);
    }
    EmailChangeRequest saved = requests.save(candidate);
    events.publish(EmailChangeJobs.verification(saved.id()));
    events.publish(EmailChangeJobs.notification(saved.id()));
    if (targetChanged) {
      auditLog.record(
          new AuditEvent(
              actor,
              AuditEventType.PERSON_EMAIL_CHANGE_REQUESTED,
              personId,
              Map.of("channel", EmailChangeChannel.ADMINISTRATION.name())));
    }
    return Optional.of(new PendingEmailChange(saved.newEmail(), saved.expiresAt()));
  }
}
