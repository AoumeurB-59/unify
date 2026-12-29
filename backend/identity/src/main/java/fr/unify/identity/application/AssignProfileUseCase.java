package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.MfaPolicy;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'attribution d'un Profil supplémentaire à un Compte utilisateur (ADR 0021, ADR
 * 0043), réservé aux détenteurs de la permission {@code identity/account/UPDATE}. Tout code de
 * Profil existant est accepté ; un code inconnu renvoie {@code 404 PROFILE_NOT_FOUND}. Le Profil
 * self-service « Élève / Adhérent » étant toujours détenu, il ne peut pas être attribué à nouveau.
 * Si l'attribution rend le Compte utilisateur porteur d'un Profil dont les métadonnées exigent le
 * MFA, le MFA TOTP obligatoire est exigé dans Keycloak avant l'enregistrement et, lorsque
 * l'exigence apparaît, les sessions actives sont révoquées afin que le MFA s'applique dès la
 * connexion suivante. Le changement est tracé dans le journal d'audit.
 */
public class AssignProfileUseCase {

  private final UserAccountRepository accounts;
  private final ProfileRepository profiles;
  private final IdentityProviderPort identityProvider;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;

  public AssignProfileUseCase(
      UserAccountRepository accounts,
      ProfileRepository profiles,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public UserAccount assign(UUID personId, String profileCode) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_UPDATE);
    validate(profileCode);
    Profile profile = requireProfile(profileCode);
    UserAccount account =
        accounts.findByPersonId(personId).orElseThrow(() -> new AccountNotFoundException(personId));
    if (account.hasProfile(profile.code())) {
      throw new ProfileAlreadyAssignedException(profile.code());
    }
    String actor = AccountAudit.requireAuthenticatedActor(currentSubject);
    Collection<Profile> before = profiles.findByCodes(account.profiles()).values();
    boolean requiredBefore = MfaPolicy.requiresMfa(before);
    boolean requiresMfa = requiredBefore || profile.mfaRequired();
    boolean newlyRequiresMfa = requiresMfa && !requiredBefore;
    UserAccount updated = account.assignProfile(profile.code());
    if (requiresMfa) {
      identityProvider.requireMfa(account.subject());
    }
    if (newlyRequiresMfa) {
      identityProvider.revokeSessions(account.subject());
    }
    UserAccount saved = accounts.save(updated);
    auditLog.record(AccountAudit.profilesChangedEvent(actor, account, saved, profile.code()));
    return saved;
  }

  private Profile requireProfile(String profileCode) {
    return profiles
        .findByCode(profileCode.trim())
        .orElseThrow(() -> new ProfileNotFoundException(profileCode));
  }

  private static void validate(String profileCode) {
    if (profileCode == null || profileCode.isBlank()) {
      throw new AccountValidationException(List.of(new AccountFieldError("profile", "REQUIRED")));
    }
  }
}
