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
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage self-service de demande de changement d'e-mail : un jeton valide et un Compte
 * utilisateur actif suffisent, sans permission matricielle, la cible étant la Personne du compte.
 * Une adresse égale à l'adresse actuelle est un no-op (`204`) sans écriture ni audit. Une adresse
 * différente valide crée (ou remplace) la demande en attente, publie les deux jobs dans l'outbox
 * (vérification à la nouvelle adresse et notification à l'ancienne) et écrit `PERSON_EMAIL_CHANGE_
 * REQUESTED` uniquement lors de la création ou d'un changement d'adresse cible, dans la même
 * transaction.
 */
public class RequestEmailChangeUseCase {

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final PersonEmailDirectoryPort personEmails;
  private final IdentityProviderPort identityProvider;
  private final EmailChangeRequestRepository requests;
  private final AuditLogRecorder auditLog;
  private final DomainEventPublisher events;
  private final Clock clock;

  public RequestEmailChangeUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonEmailDirectoryPort personEmails,
      IdentityProviderPort identityProvider,
      EmailChangeRequestRepository requests,
      AuditLogRecorder auditLog,
      DomainEventPublisher events,
      Clock clock) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.personEmails = Objects.requireNonNull(personEmails, "personEmails");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Transactional
  public Optional<PendingEmailChange> request(RequestEmailChange command) {
    Objects.requireNonNull(command, "command");
    String subject = AccountAccess.requireSubject(currentSubject, auditLog);
    UserAccount account =
        accounts.findBySubject(subject).orElseThrow(() -> new AccountNotFoundException(subject));
    AccountAccess.requireActive(subject, account, auditLog);
    PersonEmailInfo person =
        personEmails
            .findByPersonId(account.personId())
            .orElseThrow(() ->
                new IllegalStateException(
                    "Personne introuvable pour le Compte utilisateur " + account.id()));
    if (person.anonymized()) {
      throw new PersonProfileAnonymizedException();
    }
    // PostgreSQL stocke les horodatages à la microseconde près : tronquer pour que l'échéance
    // renvoyée par la réponse `202` corresponde exactement à celle relue ensuite (`GET /me`).
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    EmailChangeRequest candidate =
        EmailChangeRequest.create(
            account.personId(),
            command.email(),
            command.language(),
            subject,
            EmailChangeChannel.SELF_SERVICE,
            now);
    if (candidate.newEmail().equals(person.email())) {
      return Optional.empty();
    }
    requests.deleteExpired(now);
    if (personEmails.existsByEmailOtherThan(candidate.newEmail(), account.personId())) {
      throw new PersonEmailAlreadyExistsException();
    }
    boolean heldByForeignKeycloakUser =
        identityProvider
            .findUserByEmail(candidate.newEmail())
            .filter(existingSubject -> !existingSubject.equals(account.subject()))
            .isPresent();
    if (heldByForeignKeycloakUser) {
      throw new PersonEmailAlreadyExistsException();
    }
    Optional<EmailChangeRequest> existing = requests.findByPersonId(account.personId());
    boolean targetedByAnotherPerson =
        requests.findByNewEmail(candidate.newEmail()).stream()
            .anyMatch(request -> !request.personId().equals(account.personId()));
    if (targetedByAnotherPerson) {
      throw new PersonEmailAlreadyExistsException();
    }
    boolean targetChanged =
        existing.isEmpty() || !existing.get().newEmail().equals(candidate.newEmail());
    if (existing.isPresent()) {
      requests.deleteByPersonId(account.personId());
    }
    EmailChangeRequest saved = requests.save(candidate);
    events.publish(EmailChangeJobs.verification(saved.id()));
    events.publish(EmailChangeJobs.notification(saved.id()));
    if (targetChanged) {
      auditLog.record(
          new AuditEvent(
              subject,
              AuditEventType.PERSON_EMAIL_CHANGE_REQUESTED,
              account.personId(),
              Map.of("channel", EmailChangeChannel.SELF_SERVICE.name())));
    }
    return Optional.of(new PendingEmailChange(saved.newEmail(), saved.expiresAt()));
  }
}
