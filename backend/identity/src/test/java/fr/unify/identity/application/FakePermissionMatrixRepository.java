package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

final class FakePermissionMatrixRepository implements PermissionMatrixRepository {

  private final Map<Profile, Set<Permission>> grants = new EnumMap<>(Profile.class);
  private Collection<Profile> lastQueriedProfiles = Set.of();

  void grant(Profile profile, Permission... permissions) {
    grants.put(profile, Set.of(permissions));
  }

  Collection<Profile> lastQueriedProfiles() {
    return lastQueriedProfiles;
  }

  @Override
  public Map<Profile, Set<Permission>> findPermissionsByProfile(Collection<Profile> profiles) {
    lastQueriedProfiles = Set.copyOf(profiles);
    Map<Profile, Set<Permission>> result = new LinkedHashMap<>();
    for (Profile profile : profiles) {
      Set<Permission> granted = grants.get(profile);
      if (granted != null) {
        result.put(profile, granted);
      }
    }
    return result;
  }
}
