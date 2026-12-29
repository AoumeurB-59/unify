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
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreateProfileUseCaseTest {

  private static final UUID ADMIN_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000200");
  private static final String ADMIN_SUBJECT = "subject-profile-admin";
  private static final Instant NOW = Instant.parse("2026-02-01T10:15:30.123456789Z");

  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private AuthorizationPort authorization = requiredPermissions::add;
  private CurrentSubjectPort currentSubject = () -> Optional.of(ADMIN_SUBJECT);

  @BeforeEach
  void setUp() {
    accounts.add(
        UserAccount.create(ADMIN_PERSON_ID, ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR)));
  }

  @Test
  void createsCustomProfileWithGeneratedCodeDefaultsAndAudit() {
    ProfileView view =
        useCase()
            .create(
                new ProfileInput(
                    "  Trésorier  ",
                    "أمين الصندوق",
                    "Treasurer",
                    "  Gère la trésorerie  ",
                    "   ",
                    null,
                    null,
                    null));

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PROFILE_CREATE);
    assertThat(view.accountCount()).isZero();
    Profile created = view.profile();
    assertThat(created.code()).isEqualTo("TRESORIER");
    assertThat(created.nameFr()).isEqualTo("Trésorier");
    assertThat(created.descriptionFr()).isEqualTo("Gère la trésorerie");
    assertThat(created.descriptionAr()).isNull();
    assertThat(created.descriptionEn()).isNull();
    assertThat(created.color()).isEqualTo(ProfileColor.NEUTRAL);
    assertThat(created.mfaRequired()).isTrue();
    assertThat(created.createdAt()).isEqualTo(Instant.parse("2026-02-01T10:15:30.123456Z"));
    assertThat(profiles.findByCode("TRESORIER")).contains(created);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PROFILE_CREATED);
          assertThat(event.personId()).isEqualTo(ADMIN_PERSON_ID);
          assertThat(event.details()).containsExactly(Map.entry("profile", "TRESORIER"));
        });
  }

  @Test
  void usesExplicitFieldsAndSuffixesCollidingCode() {
    profiles.add(
        new Profile(
            "TRESORIER",
            "Ancien trésorier",
            "أمين سابق",
            "Former treasurer",
            null,
            null,
            null,
            ProfileColor.PRIMARY,
            false,
            Instant.EPOCH));

    ProfileView view =
        useCase()
            .create(
                new ProfileInput(
                    "Trésorier",
                    "أمين جديد",
                    "New treasurer",
                    "Description FR",
                    "وصف",
                    "English description",
                    "danger",
                    false));

    assertThat(view.profile().code()).isEqualTo("TRESORIER_2");
    assertThat(view.profile().color()).isEqualTo(ProfileColor.DANGER);
    assertThat(view.profile().mfaRequired()).isFalse();
    assertThat(view.profile().descriptionFr()).isEqualTo("Description FR");
    assertThat(view.profile().descriptionAr()).isEqualTo("وصف");
    assertThat(view.profile().descriptionEn()).isEqualTo("English description");
  }

  @Test
  void rejectsInvalidOrDuplicateInputWithoutCreatingOrAuditing() {
    int before = profiles.findAll().size();

    assertThatThrownBy(() ->
            useCase()
                .create(
                    new ProfileInput(
                        "Administrateur", "اسم جديد", "New name", null, null, null, null, null)))
        .isInstanceOf(ProfileValidationException.class)
        .satisfies(exception ->
            assertThat(((ProfileValidationException) exception).errors())
                .containsExactly(
                    new ProfileFieldError(
                        ProfileFieldError.NAME_FR, ProfileFieldError.NAME_ALREADY_EXISTS)));

    assertThat(profiles.findAll()).hasSize(before);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void checksPermissionBeforeValidationOrPersistence() {
    authorization =
        permission -> {
          requiredPermissions.add(permission);
          throw new AccessDeniedException("refus");
        };
    int before = profiles.findAll().size();

    assertThatThrownBy(() ->
            useCase().create(new ProfileInput(null, null, null, null, null, null, null, null)))
        .isInstanceOf(AccessDeniedException.class);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PROFILE_CREATE);
    assertThat(profiles.findAll()).hasSize(before);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsNullInput() {
    assertThatThrownBy(() -> useCase().create(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void failsWhenNoActorOrNoAccountMatchesTheAuthenticatedSubject() {
    currentSubject = Optional::empty;
    assertThatThrownBy(() ->
            useCase()
                .create(
                    new ProfileInput(
                        "Sans acteur", "بدون فاعل", "No actor", null, null, null, null, false)))
        .isInstanceOf(IllegalStateException.class);

    currentSubject = () -> Optional.of("ghost-subject");
    assertThatThrownBy(() ->
            useCase()
                .create(
                    new ProfileInput(
                        "Sans compte", "بدون حساب", "No account", null, null, null, null, false)))
        .isInstanceOf(IllegalStateException.class);

    assertThatThrownBy(() ->
            ProfileAudit.event(Optional::empty, accounts, AuditEventType.PROFILE_CREATED, Map.of()))
        .isInstanceOf(IllegalStateException.class);
  }

  private CreateProfileUseCase useCase() {
    return new CreateProfileUseCase(
        profiles, accounts, authorization, currentSubject, auditLog, clock);
  }
}
