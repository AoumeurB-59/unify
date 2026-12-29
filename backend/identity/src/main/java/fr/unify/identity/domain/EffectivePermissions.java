package fr.unify.identity.domain;

import fr.unify.shared.domain.Permission;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Calcule les droits effectifs d'un compte : l'union des permissions de ses Profils (ADR 0021).
 * Chaque permission portant son module, un droit accordé sur un module ne satisfait jamais une
 * exigence d'un autre module.
 */
public final class EffectivePermissions {

  private EffectivePermissions() {}

  /**
   * Union des permissions accordées aux Profils donnés par la matrice.
   *
   * @param profileCodes codes des Profils du compte
   * @param permissionsByProfile matrice code de Profil → permissions (un Profil absent n'accorde
   *     rien)
   * @return ensemble immuable des permissions effectives
   */
  public static Set<Permission> union(
      Collection<String> profileCodes, Map<String, Set<Permission>> permissionsByProfile) {
    Objects.requireNonNull(profileCodes, "profileCodes");
    Objects.requireNonNull(permissionsByProfile, "permissionsByProfile");
    Set<Permission> effective = new HashSet<>();
    for (String profileCode : profileCodes) {
      if (profileCode == null) {
        continue;
      }
      Set<Permission> granted = permissionsByProfile.get(profileCode);
      if (granted == null) {
        continue;
      }
      for (Permission permission : granted) {
        if (permission != null) {
          effective.add(permission);
        }
      }
    }
    return Set.copyOf(effective);
  }
}
