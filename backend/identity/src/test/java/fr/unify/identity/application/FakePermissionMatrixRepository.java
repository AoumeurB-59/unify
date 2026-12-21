package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class FakePermissionMatrixRepository implements PermissionMatrixRepository {

  private final Map<Profile, Set<Permission>> grants = new EnumMap<>(Profile.class);
  private final List<String> operations = new ArrayList<>();

  void grant(Profile profile, Permission... permissions) {
    grants.put(profile, new HashSet<>(List.of(permissions)));
  }

  List<String> operations() {
    return List.copyOf(operations);
  }

  @Override
  public Map<Profile, Set<Permission>> findPermissionsByProfile(Collection<Profile> profiles) {
    Map<Profile, Set<Permission>> result = new EnumMap<>(Profile.class);
    for (Profile profile : profiles) {
      Set<Permission> granted = grants.get(profile);
      if (granted != null) {
        result.put(profile, Set.copyOf(granted));
      }
    }
    return result;
  }

  @Override
  public void add(Profile profile, Permission permission) {
    operations.add("add:" + profile + ":" + label(permission));
    grants.computeIfAbsent(profile, ignored -> new HashSet<>()).add(permission);
  }

  @Override
  public void remove(Profile profile, Permission permission) {
    operations.add("remove:" + profile + ":" + label(permission));
    Set<Permission> granted = grants.get(profile);
    if (granted != null) {
      granted.remove(permission);
    }
  }

  private static String label(Permission permission) {
    return permission.module() + "/" + permission.feature() + "/" + permission.action();
  }
}
