package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IdentityPermissionsTest {

  @Test
  void declaresOnlyPermissionsOfTheIdentityModule() {
    assertThat(IdentityPermissions.all())
        .isNotEmpty()
        .allSatisfy(permission -> assertThat(permission.module()).isEqualTo("identity"));
  }

  @Test
  void exposesAccountManagementAndAuditReadActions() {
    assertThat(IdentityPermissions.all())
        .extracting(permission ->
            permission.module() + "/" + permission.feature() + "/" + permission.action())
        .containsExactlyInAnyOrder(
            "identity/account/READ",
            "identity/account/CREATE",
            "identity/account/UPDATE",
            "identity/account/DELETE",
            "identity/audit/READ");
  }
}
