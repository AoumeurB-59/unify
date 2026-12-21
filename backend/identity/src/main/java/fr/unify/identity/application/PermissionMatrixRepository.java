package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** Port sortant de lecture et d'écriture de la matrice Profil → permissions (ADR 0021). */
public interface PermissionMatrixRepository {

  /**
   * Retourne, pour chaque Profil demandé, les permissions qui lui sont accordées par la matrice. Un
   * Profil sans permission peut être absent de la carte.
   */
  Map<Profile, Set<Permission>> findPermissionsByProfile(Collection<Profile> profiles);

  /** Attribue une permission à un Profil dans la matrice. */
  void add(Profile profile, Permission permission);

  /** Retire une permission à un Profil dans la matrice. */
  void remove(Profile profile, Permission permission);
}
