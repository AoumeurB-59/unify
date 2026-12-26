package fr.unify.person.domain;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.shared.domain.Permission;
import org.junit.jupiter.api.Test;

class PersonPermissionsTest {

  @Test
  void declaresOnlyPermissionsOfThePersonModule() {
    assertThat(PersonPermissions.all())
        .isNotEmpty()
        .allSatisfy(permission -> assertThat(permission.module()).isEqualTo("person"));
  }

  @Test
  void exposesReadCreateUpdateAndDeletePermissionsOnThePersonFeature() {
    assertThat(PersonPermissions.all())
        .extracting(Permission::feature, Permission::action)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(
                "person", fr.unify.shared.domain.PermissionAction.READ),
            org.assertj.core.groups.Tuple.tuple(
                "person", fr.unify.shared.domain.PermissionAction.CREATE),
            org.assertj.core.groups.Tuple.tuple(
                "person", fr.unify.shared.domain.PermissionAction.UPDATE),
            org.assertj.core.groups.Tuple.tuple(
                "person", fr.unify.shared.domain.PermissionAction.DELETE));
  }
}
