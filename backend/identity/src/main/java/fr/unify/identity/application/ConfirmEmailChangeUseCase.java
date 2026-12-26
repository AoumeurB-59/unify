package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.EmailChangeRequestFieldError;
import fr.unify.identity.domain.EmailChangeRequestValidationException;
import fr.unify.identity.domain.EmailChangeToken;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.SessionRevocationPort;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage public de confirmation d'un changement d'e-mail (ADR 0040) : consomme atomiquement la
 * demande correspondant à l'empreinte du jeton reçu, puis bascule l'identité de connexion. Avant
 * toute écriture en base, Keycloak est synchronisé (e-mail, nom d'utilisateur et {@code
 * emailVerified=true}), l'activation est renvoyée si l'invitation est encore en attente et les
 * sessions sont révoquées. En cas d'échec Keycloak, rien n'est modifié en base et le jeton reste
 * utilisable. Après succès Keycloak, la mise à jour de {@code Personne.email}, la suppression de la
 * demande, la révocation enregistrée et l'audit {@code PERSON_UPDATED} ({@code fields=email},
 * acteur = demandeur d'origine, aucune valeur d'adresse) sont dans la même transaction.
 */
public class ConfirmEmailChangeUseCase {

  private final EmailChangeRequestRepository requests;
  private final UserAccountRepository accounts;
  private final PersonEmailDirectoryPort personEmails;
  private final PersonEmailUpdatePort personEmailUpdates;
  private final IdentityProviderPort identityProvider;
  private final SessionRevocationPort sessionRevocations;
  private final AuditLogRecorder auditLog;
  private final Clock clock;

  public ConfirmEmailChangeUseCase(
      EmailChangeRequestRepository requests,
      UserAccountRepository accounts,
      PersonEmailDirectoryPort personEmails,
      PersonEmailUpdatePort personEmailUpdates,
      IdentityProviderPort identityProvider,
      SessionRevocationPort sessionRevocations,
      AuditLogRecorder auditLog,
      Clock clock) {
    this.requests = Objects.requireNonNull(requests, "requests");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.personEmails = Objects.requireNonNull(personEmails, "personEmails");
    this.personEmailUpdates = Objects.requireNonNull(personEmailUpdates, "personEmailUpdates");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.sessionRevocations = Objects.requireNonNull(sessionRevocations, "sessionRevocations");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Transactional(noRollbackFor = InvalidEmailChangeTokenException.class)
  public void confirm(String rawToken) {
    String token = requireValidToken(rawToken);
    String tokenHash = EmailChangeToken.hash(token);
    Instant now = clock.instant();
    requests.deleteExpired(now);
    EmailChangeRequest request =
        requests
            .findByTokenHashForUpdate(tokenHash)
            .filter(found -> !found.isExpiredAt(now))
            .orElseThrow(InvalidEmailChangeTokenException::new);

    PersonEmailInfo person =
        personEmails
            .findByPersonId(request.personId())
            .orElseThrow(() ->
                new IllegalStateException(
                    "Personne introuvable pour la demande de changement d'e-mail " + request.id()));
    if (person.anonymized()) {
      throw new PersonProfileAnonymizedException();
    }
    if (personEmails.existsByEmailOtherThan(request.newEmail(), request.personId())) {
      throw new PersonEmailAlreadyExistsException();
    }
    boolean targetedByAnotherPendingRequest =
        requests.findByNewEmail(request.newEmail()).stream()
            .anyMatch(other -> !other.id().equals(request.id()));
    if (targetedByAnotherPendingRequest) {
      throw new PersonEmailAlreadyExistsException();
    }
    UserAccount account =
        accounts
            .findByPersonId(request.personId())
            .orElseThrow(() -> new AccountNotFoundException(request.personId()));
    boolean heldByForeignKeycloakUser =
        identityProvider
            .findUserByEmail(request.newEmail())
            .filter(existingSubject -> !existingSubject.equals(account.subject()))
            .isPresent();
    if (heldByForeignKeycloakUser) {
      throw new PersonEmailAlreadyExistsException();
    }

    // Appels Keycloak avant toute écriture en base : un échec laisse le jeton utilisable.
    identityProvider.updateLoginEmail(account.subject(), request.newEmail());
    identityProvider.revokeSessions(account.subject());
    if (account.isInvitationPending()) {
      identityProvider.sendActivationEmail(account.subject());
    }

    personEmailUpdates.updateEmail(request.personId(), request.newEmail());
    requests.deleteByPersonId(request.personId());
    sessionRevocations.revoke(account.subject());
    auditLog.record(
        new AuditEvent(
            request.requestedBy(),
            AuditEventType.PERSON_UPDATED,
            request.personId(),
            Map.of("fields", "email")));
  }

  private static String requireValidToken(String rawToken) {
    List<EmailChangeRequestFieldError> errors = new ArrayList<>();
    if (rawToken == null || rawToken.isBlank()) {
      errors.add(new EmailChangeRequestFieldError("token", EmailChangeRequestFieldError.REQUIRED));
    } else if (rawToken.length() > EmailChangeToken.MAX_LENGTH) {
      errors.add(new EmailChangeRequestFieldError("token", EmailChangeRequestFieldError.TOO_LONG));
    }
    if (!errors.isEmpty()) {
      throw new EmailChangeRequestValidationException(errors);
    }
    return rawToken;
  }
}
