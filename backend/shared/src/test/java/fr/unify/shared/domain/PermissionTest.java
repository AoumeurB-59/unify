package fr.unify.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PermissionTest {

  @Test
  void equalityIsBasedOnModuleFeatureAndAction() {
    Permission read = new Permission("person", "person", PermissionAction.READ);
    Permission sameRead = new Permission("person", "person", PermissionAction.READ);
    Permission create = new Permission("person", "person", PermissionAction.CREATE);
    Permission otherModule = new Permission("identity", "person", PermissionAction.READ);

    assertThat(read).isEqualTo(sameRead).hasSameHashCodeAs(sameRead);
    assertThat(read).isNotEqualTo(create).isNotEqualTo(otherModule);
  }

  @Test
  void exposesCanonicalLabel() {
    assertThat(new Permission("person", "person", PermissionAction.READ).label())
        .isEqualTo("person/person/READ");
  }

  @Test
  void rejectsBlankModuleOrFeatureAndMissingAction() {
    assertThatThrownBy(() -> new Permission(" ", "person", PermissionAction.READ))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Permission("person", "", PermissionAction.READ))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Permission(null, "person", PermissionAction.READ))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new Permission("person", "person", null))
        .isInstanceOf(NullPointerException.class);
  }
}
