package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.ProfileColor;
import fr.unify.shared.application.AuthorizationPort;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de création d'un Profil personnalisé (ADR 0043), réservé aux détenteurs de la
 * permission {@code identity/profile/CREATE}. La permission est vérifiée avant toute validation de
 * corps. Le Profil naît sans permission, avec un code généré immuable ; la création et sa trace
 * d'audit {@code PROFILE_CREATED} sont écrites dans la même transaction.
 */
public class CreateProfileUseCase {

  private final ProfileRepository profiles;
  private final UserAccountRepository accounts;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;
  private final Clock clock;

  public CreateProfileUseCase(
      ProfileRepository profiles,
      UserAccountRepository accounts,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog,
      Clock clock) {
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Transactional
  public ProfileView create(ProfileInput input) {
    Objects.requireNonNull(input, "input");
    authorization.require(IdentityPermissions.PROFILE_CREATE);
    ProfileValidator.Fields fields =
        ProfileValidator.validate(
            input, profiles, null, ProfileColor.NEUTRAL, /* defaultMfaRequired= */ true);
    String code = ProfileCodeGenerator.generate(fields.nameFr(), profiles::existsCodeOrHistory);
    Instant createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
    Profile profile =
        new Profile(
            code,
            fields.nameFr(),
            fields.nameAr(),
            fields.nameEn(),
            fields.descriptionFr(),
            fields.descriptionAr(),
            fields.descriptionEn(),
            fields.color(),
            fields.mfaRequired(),
            createdAt);
    profiles.create(profile);
    auditLog.record(
        ProfileAudit.event(
            currentSubject,
            accounts,
            AuditEventType.PROFILE_CREATED,
            Map.of("profile", profile.code())));
    return new ProfileView(profile, 0L);
  }
}
