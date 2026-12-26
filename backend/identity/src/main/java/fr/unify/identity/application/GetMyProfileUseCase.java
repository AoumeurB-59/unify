package fr.unify.identity.application;

import fr.unify.identity.domain.UserAccount;
import java.util.Objects;
import java.util.Optional;

/**
 * Cas d'usage « mon profil » : retourne l'identité, l'e-mail, le téléphone facultatif, l'éventuelle
 * demande de changement d'e-mail en attente et les Profils de l'utilisateur.
 */
public final class GetMyProfileUseCase {

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final PersonDirectoryPort personDirectory;
  private final AuditLogRecorder auditLog;
  private final AcceptPendingInvitationUseCase acceptPendingInvitation;
  private final PendingEmailChangeLookup pendingEmailChanges;

  public GetMyProfileUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonDirectoryPort personDirectory,
      AuditLogRecorder auditLog,
      AcceptPendingInvitationUseCase acceptPendingInvitation,
      PendingEmailChangeLookup pendingEmailChanges) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.personDirectory = Objects.requireNonNull(personDirectory, "personDirectory");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.acceptPendingInvitation =
        Objects.requireNonNull(acceptPendingInvitation, "acceptPendingInvitation");
    this.pendingEmailChanges = Objects.requireNonNull(pendingEmailChanges, "pendingEmailChanges");
  }

  public MyProfile get() {
    String subject = AccountAccess.requireSubject(currentSubject, auditLog);
    UserAccount account =
        accounts.findBySubject(subject).orElseThrow(() -> new AccountNotFoundException(subject));
    AccountAccess.requireActive(subject, account, auditLog);
    UserAccount resolved = acceptPendingInvitation.acceptIfPending(subject, account);
    PersonSummary person =
        personDirectory
            .findById(resolved.personId())
            .orElseThrow(() ->
                new IllegalStateException(
                    "Personne introuvable pour le Compte utilisateur " + resolved.id()));
    Optional<PendingEmailChange> pending = pendingEmailChanges.find(resolved.personId());
    return new MyProfile(
        person.id(),
        person.lastName(),
        person.firstName(),
        person.birthDate(),
        person.email(),
        person.phone(),
        pending.map(PendingEmailChange::pendingEmail).orElse(null),
        pending.map(PendingEmailChange::pendingEmailExpiresAt).orElse(null),
        resolved.profiles());
  }
}
