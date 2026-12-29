package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GetPermissionMatrixUseCaseTest {

  private static final Permission PERSON_READ =
      new Permission("person", "person", PermissionAction.READ);
  private static final Permission PERSON_CREATE =
      new Permission("person", "person", PermissionAction.CREATE);

  private final FakePermissionMatrixRepository matrix = new FakePermissionMatrixRepository();
  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private boolean authorized = true;
  private final PermissionCatalogPort catalog =
      () -> Set.of(PERSON_READ, PERSON_CREATE, IdentityPermissions.ACCOUNT_READ);
  private final GetPermissionMatrixUseCase useCase =
      new GetPermissionMatrixUseCase(
          matrix,
          profiles,
          catalog,
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new AccessDeniedException("refus");
            }
          });

  @Test
  void requiresPermissionMatrixReadPermission() {
    authorized = false;

    assertThatThrownBy(useCase::get).isInstanceOf(AccessDeniedException.class);
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PERMISSION_MATRIX_READ);
  }

  @Test
  void returnsAllProfilesWithSortedPermissionsAndCatalog() {
    matrix.grant(Profile.ADMINISTRATEUR, PERSON_READ, IdentityPermissions.ACCOUNT_READ);
    matrix.grant(Profile.INTERVENANT, PERSON_READ);

    PermissionMatrixView view = useCase.get();

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PERMISSION_MATRIX_READ);
    assertThat(view.catalog())
        .containsExactly(IdentityPermissions.ACCOUNT_READ, PERSON_CREATE, PERSON_READ);
    assertThat(view.profiles())
        .extracting(ProfilePermissionsView::profile)
        .containsExactlyElementsOf(Profile.CANONICAL_CODES);
    ProfilePermissionsView admin = view.profiles().get(0);
    assertThat(admin.permissions()).containsExactly(IdentityPermissions.ACCOUNT_READ, PERSON_READ);
    assertThat(admin.effectivePermissions())
        .containsExactly(IdentityPermissions.ACCOUNT_READ, PERSON_READ);
    ProfilePermissionsView intervenant = view.profiles().get(2);
    assertThat(intervenant.permissions()).containsExactly(PERSON_READ);
    assertThat(intervenant.effectivePermissions()).containsExactly(PERSON_READ);
    ProfilePermissionsView eleve = view.profiles().get(3);
    assertThat(eleve.permissions()).isEmpty();
    assertThat(eleve.effectivePermissions()).isEmpty();
  }

  @Test
  void returnsEffectivePermissionsOfASingleProfile() {
    matrix.grant(Profile.INTERVENANT, PERSON_READ);

    EffectivePermissionsView effective = useCase.getEffective(Profile.INTERVENANT);

    assertThat(effective.profile()).isEqualTo(Profile.INTERVENANT);
    assertThat(effective.effectivePermissions()).containsExactly(PERSON_READ);
  }

  @Test
  void requiresReadPermissionForEffectivePermissionsAndRejectsNullProfile() {
    authorized = false;
    assertThatThrownBy(() -> useCase.getEffective(Profile.INTERVENANT))
        .isInstanceOf(AccessDeniedException.class);
    authorized = true;
    assertThatThrownBy(() -> useCase.getEffective(null)).isInstanceOf(NullPointerException.class);
  }
}
