package fr.unify.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class JpaPermissionMatrixRepositoryAdapterTest {

  private final SpringDataProfilePermissionRepository springRepository =
      mock(SpringDataProfilePermissionRepository.class);
  private final JpaPermissionMatrixRepositoryAdapter adapter =
      new JpaPermissionMatrixRepositoryAdapter(springRepository);

  @Test
  void groupsPermissionsByProfile() {
    ProfilePermissionEntity accountRead =
        entity(Profile.ADMINISTRATEUR, "identity", "account", PermissionAction.READ);
    ProfilePermissionEntity accountCreate =
        entity(Profile.ADMINISTRATEUR, "identity", "account", PermissionAction.CREATE);
    when(springRepository.findByIdProfileIn(anyCollection()))
        .thenReturn(List.of(accountRead, accountCreate));

    Map<Profile, Set<Permission>> permissions =
        adapter.findPermissionsByProfile(
            EnumSet.of(Profile.ADMINISTRATEUR, Profile.ELEVE_ADHERENT));

    assertThat(permissions)
        .containsOnlyKeys(Profile.ADMINISTRATEUR)
        .containsEntry(
            Profile.ADMINISTRATEUR,
            Set.of(
                new Permission("identity", "account", PermissionAction.READ),
                new Permission("identity", "account", PermissionAction.CREATE)));
  }

  @Test
  void returnsEmptyMatrixWhenNoProfileRequested() {
    assertThat(adapter.findPermissionsByProfile(Set.of())).isEmpty();
  }

  @Test
  void rejectsNullProfiles() {
    assertThatThrownBy(() -> adapter.findPermissionsByProfile(null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void addsPermissionToProfile() {
    Permission permission = new Permission("person", "person", PermissionAction.READ);

    adapter.add(Profile.INTERVENANT, permission);

    verify(springRepository)
        .save(
            org.mockito.ArgumentMatchers.<ProfilePermissionEntity>argThat(entity ->
                entity.profile() == Profile.INTERVENANT
                    && entity.toPermission().equals(permission)));
  }

  @Test
  void removesPermissionFromProfile() {
    adapter.remove(Profile.INTERVENANT, new Permission("person", "person", PermissionAction.READ));

    verify(springRepository)
        .deleteById(
            new ProfilePermissionId(
                Profile.INTERVENANT, "person", "person", PermissionAction.READ));
  }

  @Test
  void rejectsNullArgumentsOnWrites() {
    Permission permission = new Permission("person", "person", PermissionAction.READ);
    assertThatThrownBy(() -> adapter.add(null, permission))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> adapter.add(Profile.INTERVENANT, null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> adapter.remove(null, permission))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> adapter.remove(Profile.INTERVENANT, null))
        .isInstanceOf(NullPointerException.class);
    verify(springRepository, org.mockito.Mockito.never()).save(any());
  }

  private static ProfilePermissionEntity entity(
      Profile profile, String module, String feature, PermissionAction action) {
    return new ProfilePermissionEntity(new ProfilePermissionId(profile, module, feature, action));
  }
}
