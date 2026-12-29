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
  void exposesAccountAuditPermissionMatrixAndDesignSystemActions() {
    assertThat(IdentityPermissions.all())
        .extracting(permission ->
            permission.module() + "/" + permission.feature() + "/" + permission.action())
        .containsExactlyInAnyOrder(
            "identity/account/READ",
            "identity/account/CREATE",
            "identity/account/UPDATE",
            "identity/account/DELETE",
            "identity/profile/READ",
            "identity/profile/CREATE",
            "identity/profile/UPDATE",
            "identity/profile/DELETE",
            "identity/audit/READ",
            "identity/permission-matrix/READ",
            "identity/permission-matrix/UPDATE",
            "identity/design-system/READ",
            "identity/design-system/UPDATE");
  }

  @Test
  void protectsOnlyCoreIdentityPermissions() {
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.ACCOUNT_READ)).isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.ACCOUNT_CREATE)).isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.ACCOUNT_UPDATE)).isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.ACCOUNT_DELETE)).isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.PROFILE_READ)).isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.PROFILE_CREATE)).isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.PROFILE_UPDATE)).isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.PROFILE_DELETE)).isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.AUDIT_READ)).isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.PERMISSION_MATRIX_READ))
        .isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.PERMISSION_MATRIX_UPDATE))
        .isTrue();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.DESIGN_SYSTEM_READ)).isFalse();
    assertThat(IdentityPermissions.isProtected(IdentityPermissions.DESIGN_SYSTEM_UPDATE)).isFalse();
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
