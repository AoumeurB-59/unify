package fr.unify.identity.application;

import fr.unify.identity.domain.UserAccount;
import java.util.Objects;
import java.util.Optional;

/**
 * Cas d'usage « mon profil » : retourne l'identité, l'e-mail, le téléphone facultatif, l'éventuelle
 * demande de changement d'e-mail en attente, les codes des Profils, les permissions effectives et
 * les métadonnées d'affichage des Profils de l'utilisateur.
 */
public final class GetMyProfileUseCase {

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final ProfileRepository profiles;
  private final PermissionMatrixRepository permissions;
  private final PersonDirectoryPort personDirectory;
  private final AuditLogRecorder auditLog;
  private final AcceptPendingInvitationUseCase acceptPendingInvitation;
  private final PendingEmailChangeLookup pendingEmailChanges;

  public GetMyProfileUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      ProfileRepository profiles,
      PermissionMatrixRepository permissions,
      PersonDirectoryPort personDirectory,
      AuditLogRecorder auditLog,
      AcceptPendingInvitationUseCase acceptPendingInvitation,
      PendingEmailChangeLookup pendingEmailChanges) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.permissions = Objects.requireNonNull(permissions, "permissions");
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
    return MyProfileAssembler.assemble(resolved, person, pending, profiles, permissions);
  }
}
