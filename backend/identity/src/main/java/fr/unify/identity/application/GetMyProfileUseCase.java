package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.UserAccount;
import java.util.Objects;

/** Cas d'usage « mon profil » : retourne l'identité, l'e-mail et les Profils de l'utilisateur. */
public final class GetMyProfileUseCase {

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final PersonDirectoryPort personDirectory;
  private final AuditLogRecorder auditLog;

  public GetMyProfileUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonDirectoryPort personDirectory,
      AuditLogRecorder auditLog) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.personDirectory = Objects.requireNonNull(personDirectory, "personDirectory");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  public MyProfile get() {
    String subject = AccountAccess.requireSubject(currentSubject, auditLog);
    UserAccount account =
        accounts.findBySubject(subject).orElseThrow(() -> new AccountNotFoundException(subject));
    AccountAccess.requireActive(subject, account, auditLog);
    UserAccount resolved = acceptPendingInvitation(subject, account);
    PersonSummary person =
        personDirectory
            .findById(resolved.personId())
            .orElseThrow(() ->
                new IllegalStateException(
                    "Personne introuvable pour le Compte utilisateur " + resolved.id()));
    return new MyProfile(
        person.id(),
        person.lastName(),
        person.firstName(),
        person.birthDate(),
        person.email(),
        resolved.profiles());
  }

  private UserAccount acceptPendingInvitation(String subject, UserAccount account) {
    if (!account.isInvitationPending()) {
      return account;
    }
    UserAccount accepted = accounts.save(account.acceptInvitation());
    auditLog.record(
        AccountAudit.invitationEvent(subject, AuditEventType.INVITATION_ACCEPTED, accepted));
    return accepted;
  }
}
