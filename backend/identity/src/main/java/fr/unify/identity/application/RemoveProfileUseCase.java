package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de retrait d'un Profil à un Compte utilisateur (ADR 0021), réservé aux détenteurs de
 * la permission {@code identity/account/UPDATE}. Le Profil self-service « Élève / Adhérent » ne
 * peut jamais être retiré. Les droits effectifs du compte suivent immédiatement puisque le contrôle
 * d'accès relit les Profils du compte à chaque appel. Le retrait est tracé dans le journal d'audit.
 */
public class RemoveProfileUseCase {

  private final UserAccountRepository accounts;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;

  public RemoveProfileUseCase(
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
  public UserAccount remove(UUID personId, Profile profile) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_UPDATE);
    validate(profile);
    UserAccount account =
        accounts.findByPersonId(personId).orElseThrow(() -> new AccountNotFoundException(personId));
    if (profile == Profile.ELEVE_ADHERENT) {
      throw new SelfServiceProfileRequiredException();
    }
    if (!account.hasProfile(profile)) {
      throw new ProfileNotAssignedException(profile);
    }
    String actor = AccountAudit.requireAuthenticatedActor(currentSubject);
    UserAccount updated = account.removeProfile(profile);
    UserAccount saved = accounts.save(updated);
    auditLog.record(AccountAudit.profilesChangedEvent(actor, account, saved, profile));
    return saved;
  }

  private static void validate(Profile profile) {
    if (profile == null) {
      throw new AccountValidationException(List.of(new AccountFieldError("profile", "REQUIRED")));
    }
  }
}
