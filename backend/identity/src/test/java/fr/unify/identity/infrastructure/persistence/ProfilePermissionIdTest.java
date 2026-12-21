package fr.unify.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.PermissionAction;
import org.junit.jupiter.api.Test;

class ProfilePermissionIdTest {

  @Test
  void equalityUsesAllKeyColumns() {
    ProfilePermissionId id =
        new ProfilePermissionId(
            Profile.ADMINISTRATEUR, "identity", "account", PermissionAction.READ);
    ProfilePermissionId same =
        new ProfilePermissionId(
            Profile.ADMINISTRATEUR, "identity", "account", PermissionAction.READ);

    assertThat(id).isEqualTo(id).isEqualTo(same).hasSameHashCodeAs(same);
    assertThat(id)
        .isNotEqualTo(
            new ProfilePermissionId(
                Profile.INTERVENANT, "identity", "account", PermissionAction.READ))
        .isNotEqualTo(
            new ProfilePermissionId(
                Profile.ADMINISTRATEUR, "person", "account", PermissionAction.READ))
        .isNotEqualTo(
            new ProfilePermissionId(
                Profile.ADMINISTRATEUR, "identity", "profile", PermissionAction.READ))
        .isNotEqualTo(
            new ProfilePermissionId(
                Profile.ADMINISTRATEUR, "identity", "account", PermissionAction.CREATE))
        .isNotEqualTo("autre");
    assertThat(id.equals(null)).isFalse();
  }
}
