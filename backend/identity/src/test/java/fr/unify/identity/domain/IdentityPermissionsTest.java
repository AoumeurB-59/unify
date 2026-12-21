package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
  void exposesAccountManagementAuditAndPermissionMatrixActions() {
    assertThat(IdentityPermissions.all())
        .extracting(permission ->
            permission.module() + "/" + permission.feature() + "/" + permission.action())
        .containsExactlyInAnyOrder(
            "identity/account/READ",
            "identity/account/CREATE",
            "identity/account/UPDATE",
            "identity/account/DELETE",
            "identity/audit/READ",
            "identity/permission-matrix/READ",
            "identity/permission-matrix/UPDATE");
  }

  @Test
  void protectsOnlyPermissionsDeclaredByTheIdentityModule() {
    assertThat(IdentityPermissions.all())
        .allSatisfy(permission -> assertThat(IdentityPermissions.isProtected(permission)).isTrue());
    assertThat(
            IdentityPermissions.isProtected(
                new Permission("person", "person", PermissionAction.READ)))
        .isFalse();
  }

  @Test
  void rejectsNullPermissionWhenCheckingProtection() {
    assertThatThrownBy(() -> IdentityPermissions.isProtected(null))
        .isInstanceOf(NullPointerException.class);
  }
}
