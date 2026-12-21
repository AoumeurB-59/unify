package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import org.junit.jupiter.api.Test;

class IdentityPermissionsTest {

  @Test
  void declaresOnlyPermissionsOfTheIdentityModule() {
    assertThat(IdentityPermissions.all())
        .isNotEmpty()
        .allSatisfy(permission -> assertThat(permission.module()).isEqualTo("identity"));
  }

  @Test
  void exposesAccountManagementActions() {
    assertThat(IdentityPermissions.all())
        .extracting(Permission::action)
        .containsExactlyInAnyOrder(
            PermissionAction.READ,
            PermissionAction.CREATE,
            PermissionAction.UPDATE,
            PermissionAction.DELETE);
  }
}
