package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de suppression d'un Profil personnalisé (ADR 0043), réservé aux détenteurs de la
 * permission {@code identity/profile/DELETE}. Un Profil intégré est indestructible et un Profil
 * personnalisé encore porté par au moins un Compte utilisateur ne peut pas être supprimé. La
 * cascade retire les permissions du Profil en conservant l'historique de la matrice ; la
 * suppression et sa trace d'audit {@code PROFILE_DELETED} sont écrites dans la même transaction.
 */
public class DeleteProfileUseCase {

  private final ProfileRepository profiles;
  private final UserAccountRepository accounts;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;

  public DeleteProfileUseCase(
      ProfileRepository profiles,
      UserAccountRepository accounts,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public void delete(String code) {
    Objects.requireNonNull(code, "code");
    authorization.require(IdentityPermissions.PROFILE_DELETE);
    Profile profile =
        profiles.findByCode(code).orElseThrow(() -> new ProfileNotFoundException(code));
    if (profile.builtIn()) {
      throw new ProfileUndeletableException(code);
    }
    long accountCount = accounts.countAccountsByProfile().getOrDefault(code, 0L);
    if (accountCount > 0) {
      throw new ProfileAssignedException(code, accountCount);
    }
    if (!profiles.deleteByCode(code)) {
      throw new ProfileNotFoundException(code);
    }
    auditLog.record(
        ProfileAudit.event(
            currentSubject,
            accounts,
            AuditEventType.PROFILE_DELETED,
            Map.of("profile", profile.code())));
  }
}
