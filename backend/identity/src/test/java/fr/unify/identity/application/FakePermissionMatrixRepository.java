package fr.unify.identity.application;

import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class FakePermissionMatrixRepository implements PermissionMatrixRepository {

  private final Map<String, Set<Permission>> grants = new HashMap<>();
  private final List<String> operations = new ArrayList<>();

  public void grant(String profile, Permission... permissions) {
    grants.put(profile, new HashSet<>(List.of(permissions)));
  }

  List<String> operations() {
    return List.copyOf(operations);
  }

  @Override
  public Map<String, Set<Permission>> findPermissionsByProfile(Collection<String> profiles) {
    Map<String, Set<Permission>> result = new HashMap<>();
    for (String profile : profiles) {
      Set<Permission> granted = grants.get(profile);
      if (granted != null) {
        result.put(profile, Set.copyOf(granted));
      }
    }
    return result;
  }

  @Override
  public void add(String profile, Permission permission) {
    operations.add("add:" + profile + ":" + label(permission));
    grants.computeIfAbsent(profile, ignored -> new HashSet<>()).add(permission);
  }

  @Override
  public void remove(String profile, Permission permission) {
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
