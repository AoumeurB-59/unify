package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.ProfileColor;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UpdateProfileUseCaseTest {

  private static final UUID ADMIN_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000210");
  private static final String ADMIN_SUBJECT = "subject-profile-updater";

  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private AuthorizationPort authorization = requiredPermissions::add;
  private CurrentSubjectPort currentSubject = () -> Optional.of(ADMIN_SUBJECT);

  @BeforeEach
  void setUp() {
    accounts.add(
        UserAccount.create(ADMIN_PERSON_ID, ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR)));
  }

  @Test
  void updatesBuiltInMetadataAndAuditsChangedFields() {
    ProfileView view =
        useCase()
            .update(
                Profile.INTERVENANT,
                new ProfileInput(
                    "Encadrant",
                    "متدخل",
                    "Instructor",
                    "Anime les ateliers",
                    null,
                    null,
                    "warning",
                    false));

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PROFILE_UPDATE);
    assertThat(view.profile().code()).isEqualTo(Profile.INTERVENANT);
    assertThat(view.profile().nameFr()).isEqualTo("Encadrant");
    assertThat(view.profile().descriptionFr()).isEqualTo("Anime les ateliers");
    assertThat(view.profile().color()).isEqualTo(ProfileColor.WARNING);
    assertThat(view.profile().mfaRequired()).isFalse();
    assertThat(profiles.findByCode(Profile.INTERVENANT)).get().isEqualTo(view.profile());
    assertThat(identityProvider.mfaSubjects()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PROFILE_UPDATED);
          assertThat(event.personId()).isEqualTo(ADMIN_PERSON_ID);
          assertThat(event.details())
              .containsEntry("profile", Profile.INTERVENANT)
              .containsEntry("fields", "nameFr,descriptionFr,color");
        });
  }

  @Test
  void returnsExistingWithoutWritingWhenNothingChanges() {
    Profile before = profiles.findByCode(Profile.INTERVENANT).orElseThrow();

    ProfileView view =
        useCase()
            .update(
                Profile.INTERVENANT,
                new ProfileInput(
                    "Intervenant", "متدخل", "Instructor", null, null, null, "info", false));

    assertThat(view.profile()).isEqualTo(before);
    assertThat(auditLog.events()).isEmpty();
    assertThat(identityProvider.mfaSubjects()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
  }

  @Test
  void rejectsUnknownProfileAndImmutableAdministrator() {
    assertThatThrownBy(() ->
            useCase()
                .update(
                    "INCONNU",
                    new ProfileInput(
                        "Inconnu", "غير معروف", "Unknown", null, null, null, null, null)))
        .isInstanceOf(ProfileNotFoundException.class)
        .hasMessageContaining("INCONNU");

    assertThatThrownBy(() ->
            useCase()
                .update(
                    Profile.ADMINISTRATEUR,
                    new ProfileInput(
                        "Super admin",
                        "مسؤول",
                        "Administrator",
                        null,
                        null,
                        null,
                        "primary",
                        true)))
        .isInstanceOf(ProfileImmutableException.class)
        .hasMessageContaining(Profile.ADMINISTRATEUR);

    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsInvalidMetadataWithoutPersistingOrAuditing() {
    Profile before = profiles.findByCode(Profile.INTERVENANT).orElseThrow();

    assertThatThrownBy(() ->
            useCase()
                .update(
                    Profile.INTERVENANT,
                    new ProfileInput(
                        "Intervenant", "متدخل", "Administrator", null, null, null, "info", false)))
        .isInstanceOf(ProfileValidationException.class)
        .satisfies(exception ->
            assertThat(((ProfileValidationException) exception).errors())
                .containsExactly(
                    new ProfileFieldError(
                        ProfileFieldError.NAME_EN, ProfileFieldError.NAME_ALREADY_EXISTS)));

    assertThat(profiles.findByCode(Profile.INTERVENANT)).contains(before);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void turnsOnMfaForActiveHoldersAndRevokesOnlyNewlySubjectSessions() {
    addCustomProfile("TRESORIER", false);
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000211"),
            "subject-tresorier-alone",
            Set.of("TRESORIER")));
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000212"),
            "subject-tresorier-admin",
            Set.of("TRESORIER", Profile.ADMINISTRATEUR)));
    accounts.add(
        UserAccount.create(
                UUID.fromString("00000000-0000-0000-0000-000000000213"),
                "subject-tresorier-disabled",
                Set.of("TRESORIER"))
            .disable());
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000214"),
            "subject-admin-only",
            Set.of(Profile.ADMINISTRATEUR)));

    ProfileView view =
        useCase()
            .update(
                "TRESORIER",
                new ProfileInput(
                    "Trésorier", "أمين الصندوق", "Treasurer", null, null, null, "neutral", true));

    assertThat(view.accountCount()).isEqualTo(3);
    assertThat(view.profile().mfaRequired()).isTrue();
    assertThat(identityProvider.mfaSubjects())
        .containsExactly("subject-tresorier-alone", "subject-tresorier-admin");
    assertThat(identityProvider.revokedSubjects()).containsExactly("subject-tresorier-alone");
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> assertThat(event.details()).containsEntry("fields", "mfaRequired"));
  }

  @Test
  void turningMfaOffDoesNotCallKeycloak() {
    addCustomProfile("SECOURS", true);
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000220"),
            "subject-secours",
            Set.of("SECOURS")));

    ProfileView view =
        useCase()
            .update(
                "SECOURS",
                new ProfileInput("Secours", "إسعاف", "Backup", null, null, null, "neutral", false));

    assertThat(view.profile().mfaRequired()).isFalse();
    assertThat(identityProvider.mfaSubjects()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> assertThat(event.details()).containsEntry("fields", "mfaRequired"));
  }

  @Test
  void throwsNotFoundWhenRepositoryUpdateFails() {
    ProfileRepository failingUpdate =
        new ProfileRepository() {
          @Override
          public List<Profile> findAll() {
            return profiles.findAll();
          }

          @Override
          public Optional<Profile> findByCode(String code) {
            return profiles.findByCode(code);
          }

          @Override
          public Map<String, Profile> findByCodes(Collection<String> codes) {
            return profiles.findByCodes(codes);
          }

          @Override
          public void create(Profile profile) {
            profiles.create(profile);
          }

          @Override
          public boolean update(Profile profile) {
            return false;
          }

          @Override
          public boolean deleteByCode(String code) {
            return profiles.deleteByCode(code);
          }

          @Override
          public boolean existsCodeOrHistory(String code) {
            return profiles.existsCodeOrHistory(code);
          }
        };
    UpdateProfileUseCase failing =
        new UpdateProfileUseCase(
            failingUpdate, accounts, identityProvider, authorization, currentSubject, auditLog);

    assertThatThrownBy(() ->
            failing.update(
                Profile.INTERVENANT,
                new ProfileInput(
                    "Encadrant", "متدخل", "Instructor", null, null, null, "info", false)))
        .isInstanceOf(ProfileNotFoundException.class);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void checksPermissionBeforeLookupAndRejectsNullArguments() {
    authorization =
        permission -> {
          requiredPermissions.add(permission);
          throw new AccessDeniedException("refus");
        };

    assertThatThrownBy(() ->
            useCase()
                .update(
                    "INCONNU",
                    new ProfileInput(
                        "Inconnu", "غير معروف", "Unknown", null, null, null, null, null)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PROFILE_UPDATE);

    authorization = requiredPermissions::add;
    assertThatThrownBy(() -> useCase().update(null, null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> useCase().update(Profile.INTERVENANT, null))
        .isInstanceOf(NullPointerException.class);
  }

  private void addCustomProfile(String code, boolean mfaRequired) {
    String nameFr = code.equals("TRESORIER") ? "Trésorier" : "Secours";
    String nameAr = code.equals("TRESORIER") ? "أمين الصندوق" : "إسعاف";
    String nameEn = code.equals("TRESORIER") ? "Treasurer" : "Backup";
    profiles.add(
        new Profile(
            code,
            nameFr,
            nameAr,
            nameEn,
            null,
            null,
            null,
            ProfileColor.NEUTRAL,
            mfaRequired,
            Instant.parse("2026-02-01T00:00:00Z")));
  }

  private UpdateProfileUseCase useCase() {
    return new UpdateProfileUseCase(
        profiles, accounts, identityProvider, authorization, currentSubject, auditLog);
  }
}
