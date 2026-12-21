package fr.unify.identity.application;

import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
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
    String subject = currentSubject.currentSubject().orElse(null);
    if (subject == null) {
      auditLog.record(AccessDeniedEvents.unauthenticated());
      throw new AccessDeniedException("Aucun utilisateur authentifié");
    }
    UserAccount account =
        accounts.findBySubject(subject).orElseThrow(() -> new AccountNotFoundException(subject));
    if (!account.isActive()) {
      auditLog.record(AccessDeniedEvents.accountDisabled(subject, account.personId()));
      throw new AccessDeniedException("Compte désactivé");
    }
    PersonSummary person =
        personDirectory
            .findById(account.personId())
            .orElseThrow(() ->
                new IllegalStateException(
                    "Personne introuvable pour le Compte utilisateur " + account.id()));
    return new MyProfile(
        person.id(),
        person.lastName(),
        person.firstName(),
        person.birthDate(),
        person.email(),
        account.profiles());
  }
}
