package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.UserAccount;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage self-service d'édition de son profil : un jeton valide et un Compte utilisateur actif
 * suffisent, la cible est toujours la Personne du Compte utilisateur du sujet authentifié. Seuls
 * nom, prénom, date de naissance et téléphone sont modifiables ; une modification effective est
 * tracée dans le journal d'audit (`PERSON_UPDATED`) dans la même transaction, avec les seuls noms
 * des champs modifiés.
 */
public class UpdateMyPersonUseCase {

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final ProfileRepository profiles;
  private final PermissionMatrixRepository permissions;
  private final PersonProfileUpdatePort personUpdater;
  private final AuditLogRecorder auditLog;
  private final AcceptPendingInvitationUseCase acceptPendingInvitation;
  private final PendingEmailChangeLookup pendingEmailChanges;

  public UpdateMyPersonUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      ProfileRepository profiles,
      PermissionMatrixRepository permissions,
      PersonProfileUpdatePort personUpdater,
      AuditLogRecorder auditLog,
      AcceptPendingInvitationUseCase acceptPendingInvitation,
      PendingEmailChangeLookup pendingEmailChanges) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.permissions = Objects.requireNonNull(permissions, "permissions");
    this.personUpdater = Objects.requireNonNull(personUpdater, "personUpdater");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.acceptPendingInvitation =
        Objects.requireNonNull(acceptPendingInvitation, "acceptPendingInvitation");
    this.pendingEmailChanges = Objects.requireNonNull(pendingEmailChanges, "pendingEmailChanges");
  }

  @Transactional
  public MyProfile update(UpdateMyPerson command) {
    Objects.requireNonNull(command, "command");
    String subject = AccountAccess.requireSubject(currentSubject, auditLog);
    UserAccount account =
        accounts.findBySubject(subject).orElseThrow(() -> new AccountNotFoundException(subject));
    AccountAccess.requireActive(subject, account, auditLog);
    PersonProfileUpdateResult result =
        personUpdater.update(
            account.personId(),
            new PersonProfileUpdate(
                command.lastName(), command.firstName(), command.birthDate(), command.phone()));
    UserAccount resolved = account;
    if (!result.changedFields().isEmpty()) {
      resolved = acceptPendingInvitation.acceptIfPending(subject, account);
      auditLog.record(
          new AuditEvent(
              subject,
              AuditEventType.PERSON_UPDATED,
              account.personId(),
              Map.of("fields", String.join(",", result.changedFields()))));
    }
    PersonSummary person = result.person();
    Optional<PendingEmailChange> pending = pendingEmailChanges.find(account.personId());
    return MyProfileAssembler.assemble(resolved, person, pending, profiles, permissions);
  }
}
