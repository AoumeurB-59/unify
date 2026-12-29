package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.MfaPolicy;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de modification d'un Profil (ADR 0043), réservé aux détenteurs de la permission
 * {@code identity/profile/UPDATE}. Le Profil Administrateur est immuable ; les quatre autres
 * Profils intégrés restent modifiables sans changement de code. Passer « MFA obligatoire » de faux
 * à vrai exige aussitôt le TOTP Keycloak pour chaque Compte utilisateur actif porteur et révoque
 * les sessions de ceux qui n'étaient pas déjà soumis au MFA. La modification et sa trace d'audit
 * {@code PROFILE_UPDATED} sont écrites dans la même transaction.
 */
public class UpdateProfileUseCase {

  private final ProfileRepository profiles;
  private final UserAccountRepository accounts;
  private final IdentityProviderPort identityProvider;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;

  public UpdateProfileUseCase(
      ProfileRepository profiles,
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public ProfileView update(String code, ProfileInput input) {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(input, "input");
    authorization.require(IdentityPermissions.PROFILE_UPDATE);
    Profile existing =
        profiles.findByCode(code).orElseThrow(() -> new ProfileNotFoundException(code));
    if (existing.immutable()) {
      throw new ProfileImmutableException(code);
    }
    ProfileValidator.Fields fields =
        ProfileValidator.validate(
            input, profiles, existing.code(), existing.color(), existing.mfaRequired());
    Profile updated = withFields(existing, fields);
    List<String> changedFields = changedFields(existing, updated);
    long accountCount = accounts.countAccountsByProfile().getOrDefault(code, 0L);
    if (changedFields.isEmpty()) {
      return new ProfileView(existing, accountCount);
    }
    boolean mfaTurnedOn = !existing.mfaRequired() && updated.mfaRequired();
    List<MfaTarget> mfaTargets = mfaTurnedOn ? mfaTargetsFor(existing.code()) : List.of();
    if (!profiles.update(updated)) {
      throw new ProfileNotFoundException(code);
    }
    auditLog.record(
        ProfileAudit.event(
            currentSubject,
            accounts,
            AuditEventType.PROFILE_UPDATED,
            Map.of("profile", updated.code(), "fields", String.join(",", changedFields))));
    applyMfaPolicy(mfaTargets);
    return new ProfileView(updated, accountCount);
  }

  private static Profile withFields(Profile existing, ProfileValidator.Fields fields) {
    return new Profile(
        existing.code(),
        fields.nameFr(),
        fields.nameAr(),
        fields.nameEn(),
        fields.descriptionFr(),
        fields.descriptionAr(),
        fields.descriptionEn(),
        fields.color(),
        fields.mfaRequired(),
        existing.createdAt());
  }

  private static List<String> changedFields(Profile before, Profile after) {
    List<String> changed = new ArrayList<>();
    addIfChanged(changed, "nameFr", before.nameFr(), after.nameFr());
    addIfChanged(changed, "nameAr", before.nameAr(), after.nameAr());
    addIfChanged(changed, "nameEn", before.nameEn(), after.nameEn());
    addIfChanged(changed, "descriptionFr", before.descriptionFr(), after.descriptionFr());
    addIfChanged(changed, "descriptionAr", before.descriptionAr(), after.descriptionAr());
    addIfChanged(changed, "descriptionEn", before.descriptionEn(), after.descriptionEn());
    if (before.color() != after.color()) {
      changed.add("color");
    }
    if (before.mfaRequired() != after.mfaRequired()) {
      changed.add("mfaRequired");
    }
    return List.copyOf(changed);
  }

  private static void addIfChanged(
      List<String> changed, String field, String before, String after) {
    if (!Objects.equals(before, after)) {
      changed.add(field);
    }
  }

  private List<MfaTarget> mfaTargetsFor(String profileCode) {
    List<MfaTarget> targets = new ArrayList<>();
    for (UserAccount account : accounts.findAllByProfile(profileCode)) {
      if (!account.isActive()) {
        continue;
      }
      boolean alreadyRequired =
          MfaPolicy.requiresMfa(profiles.findByCodes(account.profiles()).values());
      targets.add(new MfaTarget(account.subject(), alreadyRequired));
    }
    return List.copyOf(targets);
  }

  private void applyMfaPolicy(List<MfaTarget> targets) {
    for (MfaTarget target : targets) {
      identityProvider.requireMfa(target.subject());
      if (!target.alreadyRequired()) {
        identityProvider.revokeSessions(target.subject());
      }
    }
  }

  private record MfaTarget(String subject, boolean alreadyRequired) {}
}
