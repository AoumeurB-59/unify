package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.ProfileColor;
import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProfileCatalogUseCaseTest {

  private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

  private final List<Permission> requiredPermissions = new ArrayList<>();
  private boolean authorized = true;
  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final ListProfilesUseCase listUseCase =
      new ListProfilesUseCase(
          profiles,
          accounts,
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new fr.unify.shared.application.AccessDeniedException("refus");
            }
          });
  private final GetProfileUseCase getUseCase =
      new GetProfileUseCase(
          profiles,
          accounts,
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new fr.unify.shared.application.AccessDeniedException("refus");
            }
          });

  @Test
  void listsBuiltInThenCustomProfilesOrderedWithAccountCounts() {
    profiles.add(custom("SECURISE", BASE.plusSeconds(20)));
    profiles.add(custom("ACCUEIL", BASE.plusSeconds(10)));
    UUID personId = UUID.fromString("00000000-0000-0000-0000-000000000900");
    accounts.add(
        fr.unify.identity.domain.UserAccount.create(personId, "subject-1", Set.of("ACCUEIL")));
    accounts.add(
        fr.unify.identity.domain.UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000901"),
            "subject-2",
            Set.of("ACCUEIL", Profile.ADMINISTRATEUR)));

    List<ProfileView> views = listUseCase.list();

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PROFILE_READ);
    assertThat(views)
        .extracting(view -> view.profile().code())
        .containsExactly(
            Profile.ADMINISTRATEUR,
            Profile.PERSONNEL_ADMINISTRATIF,
            Profile.INTERVENANT,
            Profile.ELEVE_ADHERENT,
            Profile.PARENT_RESPONSABLE_LEGAL,
            "ACCUEIL",
            "SECURISE");
    assertThat(views.get(0).accountCount()).isEqualTo(1);
    assertThat(views.get(5).accountCount()).isEqualTo(2);
    assertThat(views.get(6).accountCount()).isZero();
  }

  @Test
  void returnsProfileDetailAndRejectsUnknownCode() {
    ProfileView detail = getUseCase.get(Profile.INTERVENANT);
    assertThat(detail.profile().nameFr()).isEqualTo("Intervenant");
    assertThat(detail.accountCount()).isZero();

    assertThatThrownBy(() -> getUseCase.get("INCONNU"))
        .isInstanceOf(ProfileNotFoundException.class)
        .hasMessageContaining("INCONNU");
    assertThatThrownBy(() -> getUseCase.get(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void requiresProfileReadPermissionBeforeAnyLookup() {
    authorized = false;
    assertThatThrownBy(listUseCase::list)
        .isInstanceOf(fr.unify.shared.application.AccessDeniedException.class);
    assertThatThrownBy(() -> getUseCase.get(Profile.ADMINISTRATEUR))
        .isInstanceOf(fr.unify.shared.application.AccessDeniedException.class);
    assertThat(requiredPermissions)
        .containsExactly(IdentityPermissions.PROFILE_READ, IdentityPermissions.PROFILE_READ);
  }

  private static Profile custom(String code, Instant createdAt) {
    return new Profile(
        code,
        "Nom " + code,
        "اسم " + code,
        "Name " + code,
        null,
        null,
        null,
        ProfileColor.NEUTRAL,
        false,
        createdAt);
  }
}
