package fr.unify.identity.application;

import fr.unify.shared.domain.Permission;

/** Signale le retrait d'une permission qui n'est pas accordée au Profil. */
public final class PermissionNotGrantedException extends RuntimeException {

  public PermissionNotGrantedException(String profile, Permission permission) {
    super("La permission " + permission.label() + " n'est pas accordée au Profil " + profile);
  }
}
