package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.application.PermissionMatrixRepository;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Repository;

/** Adaptateur JPA du port de lecture et d'écriture de la matrice Profil → permissions. */
@Repository
public class JpaPermissionMatrixRepositoryAdapter implements PermissionMatrixRepository {

  private final SpringDataProfilePermissionRepository repository;

  public JpaPermissionMatrixRepositoryAdapter(SpringDataProfilePermissionRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  @Override
  public Map<Profile, Set<Permission>> findPermissionsByProfile(Collection<Profile> profiles) {
    Objects.requireNonNull(profiles, "profiles");
    Map<Profile, Set<Permission>> result = new EnumMap<>(Profile.class);
    if (profiles.isEmpty()) {
      return result;
    }
    List<ProfilePermissionEntity> rows = repository.findByIdProfileIn(profiles);
    for (ProfilePermissionEntity row : rows) {
      result.computeIfAbsent(row.profile(), profile -> new HashSet<>()).add(row.toPermission());
    }
    return result;
  }

  @Override
  public void add(Profile profile, Permission permission) {
    Objects.requireNonNull(profile, "profile");
    Objects.requireNonNull(permission, "permission");
    repository.save(new ProfilePermissionEntity(id(profile, permission)));
  }

  @Override
  public void remove(Profile profile, Permission permission) {
    Objects.requireNonNull(profile, "profile");
    Objects.requireNonNull(permission, "permission");
    repository.deleteById(id(profile, permission));
  }

  private static ProfilePermissionId id(Profile profile, Permission permission) {
    return new ProfilePermissionId(
        profile, permission.module(), permission.feature(), permission.action());
  }
}
