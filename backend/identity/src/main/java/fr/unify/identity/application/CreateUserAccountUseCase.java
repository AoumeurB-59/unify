package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de création d'un Compte utilisateur pour une Personne, en exigeant la permission
 * {@code identity/account/CREATE}, en imposant au plus un compte par Personne, en laissant le
 * domaine attribuer automatiquement le Profil self-service et en traçant la création dans le
 * journal d'audit (ADR 0030).
 */
public class CreateUserAccountUseCase {

  private final UserAccountRepository accounts;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;

  public CreateUserAccountUseCase(
      UserAccountRepository accounts,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public UserAccount create(UUID personId, String subject, Collection<Profile> profiles) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_CREATE);
    UserAccount account = UserAccount.create(personId, subject, profiles);
    if (accounts.existsByPersonId(personId)) {
      throw new UserAccountAlreadyExistsForPersonException(personId);
    }
    String actor = AccountAudit.requireAuthenticatedActor(currentSubject);
    UserAccount saved = accounts.save(account);
    auditLog.record(AccountAudit.profilesEvent(actor, AuditEventType.ACCOUNT_CREATED, saved));
    return saved;
  }
}
