package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.shared.domain.Permission;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EffectivePermissionsTest {

  @Test
  void unionsPermissionsOfAllProfilesWithoutDuplicates() {
    Map<Profile, Set<Permission>> matrix =
        Map.of(
            Profile.ADMINISTRATEUR, Set.of(IdentityPermissions.ACCOUNT_READ),
            Profile.INTERVENANT,
                Set.of(IdentityPermissions.ACCOUNT_READ, IdentityPermissions.ACCOUNT_UPDATE));

    Set<Permission> effective =
        EffectivePermissions.union(EnumSet.of(Profile.ADMINISTRATEUR, Profile.INTERVENANT), matrix);

    assertThat(effective)
        .containsExactlyInAnyOrder(
            IdentityPermissions.ACCOUNT_READ, IdentityPermissions.ACCOUNT_UPDATE);
  }

  @Test
  void grantsNothingToProfilesWithoutPermissions() {
    assertThat(
            EffectivePermissions.union(
                EnumSet.of(Profile.ELEVE_ADHERENT, Profile.PARENT_RESPONSABLE_LEGAL), Map.of()))
        .isEmpty();
  }

  @Test
  void keepsPermissionsScopedToTheirModule() {
    Permission personRead =
        new Permission("person", "person", fr.unify.shared.domain.PermissionAction.READ);
    Map<Profile, Set<Permission>> matrix = Map.of(Profile.ADMINISTRATEUR, Set.of(personRead));

    Set<Permission> effective =
        EffectivePermissions.union(EnumSet.of(Profile.ADMINISTRATEUR), matrix);

    assertThat(effective).contains(personRead);
    assertThat(effective)
        .doesNotContain(
            new Permission("identity", "person", fr.unify.shared.domain.PermissionAction.READ));
  }

  @Test
  void ignoresNullProfilesAndNullPermissionEntries() {
    Permission personRead =
        new Permission("person", "person", fr.unify.shared.domain.PermissionAction.READ);
    Map<Profile, Set<Permission>> matrix =
        Map.of(Profile.ADMINISTRATEUR, new java.util.HashSet<>(Arrays.asList(personRead, null)));

    assertThat(EffectivePermissions.union(Arrays.asList(Profile.ADMINISTRATEUR, null), matrix))
        .containsExactly(personRead);
  }

  @Test
  void rejectsNullArguments() {
    assertThatThrownBy(() -> EffectivePermissions.union(null, Map.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> EffectivePermissions.union(Set.of(), null))
        .isInstanceOf(NullPointerException.class);
  }
}
