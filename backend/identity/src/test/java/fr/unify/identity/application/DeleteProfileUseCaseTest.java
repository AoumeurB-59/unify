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

class DeleteProfileUseCaseTest {

  private static final UUID ADMIN_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000230");
  private static final String ADMIN_SUBJECT = "subject-profile-deleter";

  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private AuthorizationPort authorization = requiredPermissions::add;
  private CurrentSubjectPort currentSubject = () -> Optional.of(ADMIN_SUBJECT);

  @BeforeEach
  void setUp() {
    profiles.add(
        new Profile(
            "TRESORIER",
            "Trésorier",
            "أمين الصندوق",
            "Treasurer",
            null,
            null,
            null,
            ProfileColor.NEUTRAL,
            false,
            Instant.parse("2026-02-01T00:00:00Z")));
    accounts.add(
        UserAccount.create(ADMIN_PERSON_ID, ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR)));
  }

  @Test
  void deletesUnassignedCustomProfileAndAudits() {
    useCase().delete("TRESORIER");

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PROFILE_DELETE);
    assertThat(profiles.findByCode("TRESORIER")).isEmpty();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PROFILE_DELETED);
          assertThat(event.personId()).isEqualTo(ADMIN_PERSON_ID);
          assertThat(event.details()).containsExactly(Map.entry("profile", "TRESORIER"));
        });
  }

  @Test
  void refusesToDeleteBuiltInProfiles() {
    assertThatThrownBy(() -> useCase().delete(Profile.INTERVENANT))
        .isInstanceOf(ProfileUndeletableException.class)
        .hasMessageContaining(Profile.INTERVENANT);
    assertThatThrownBy(() -> useCase().delete(Profile.ADMINISTRATEUR))
        .isInstanceOf(ProfileUndeletableException.class)
        .hasMessageContaining(Profile.ADMINISTRATEUR);

    assertThat(profiles.findByCode(Profile.INTERVENANT)).isPresent();
    assertThat(profiles.findByCode(Profile.ADMINISTRATEUR)).isPresent();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesToDeleteCustomProfileStillAssignedToAccounts() {
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000231"),
            "subject-tresorier-1",
            Set.of("TRESORIER")));
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000232"),
            "subject-tresorier-2",
            Set.of("TRESORIER")));

    assertThatThrownBy(() -> useCase().delete("TRESORIER"))
        .isInstanceOf(ProfileAssignedException.class)
        .satisfies(exception -> {
          ProfileAssignedException assigned = (ProfileAssignedException) exception;
          assertThat(assigned.profileCode()).isEqualTo("TRESORIER");
          assertThat(assigned.accountCount()).isEqualTo(2);
        });

    assertThat(profiles.findByCode("TRESORIER")).isPresent();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsUnknownProfile() {
    assertThatThrownBy(() -> useCase().delete("INCONNU"))
        .isInstanceOf(ProfileNotFoundException.class)
        .hasMessageContaining("INCONNU");
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void throwsNotFoundWhenDeleteReportsNoRowRemoved() {
    ProfileRepository failingDelete =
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
            return profiles.update(profile);
          }

          @Override
          public boolean deleteByCode(String code) {
            return false;
          }

          @Override
          public boolean existsCodeOrHistory(String code) {
            return profiles.existsCodeOrHistory(code);
          }
        };
    DeleteProfileUseCase failing =
        new DeleteProfileUseCase(failingDelete, accounts, authorization, currentSubject, auditLog);

    assertThatThrownBy(() -> failing.delete("TRESORIER"))
        .isInstanceOf(ProfileNotFoundException.class);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void checksPermissionBeforeLookupAndRejectsNullCode() {
    authorization =
        permission -> {
          requiredPermissions.add(permission);
          throw new AccessDeniedException("refus");
        };

    assertThatThrownBy(() -> useCase().delete("INCONNU")).isInstanceOf(AccessDeniedException.class);
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PROFILE_DELETE);

    authorization = requiredPermissions::add;
    assertThatThrownBy(() -> useCase().delete(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void failsWhenAuthenticatedActorHasNoAccount() {
    currentSubject = () -> Optional.of("ghost-subject");

    assertThatThrownBy(() -> useCase().delete("TRESORIER"))
        .isInstanceOf(IllegalStateException.class);
  }

  private DeleteProfileUseCase useCase() {
    return new DeleteProfileUseCase(profiles, accounts, authorization, currentSubject, auditLog);
  }
}
