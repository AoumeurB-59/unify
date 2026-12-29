package fr.unify.identity.application;

import fr.unify.shared.domain.Permission;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** Port sortant de lecture et d'écriture de la matrice Profil → permissions (ADR 0021). */
public interface PermissionMatrixRepository {

  /**
   * Retourne, pour chaque code de Profil demandé, les permissions qui lui sont accordées par la
   * matrice. Un Profil sans permission peut être absent de la carte.
   */
  Map<String, Set<Permission>> findPermissionsByProfile(Collection<String> profiles);

  /** Attribue une permission à un Profil dans la matrice. */
  void add(String profile, Permission permission);

  /** Retire une permission à un Profil dans la matrice. */
  void remove(String profile, Permission permission);
}
