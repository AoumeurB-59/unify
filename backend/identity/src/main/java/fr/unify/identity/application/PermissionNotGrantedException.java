package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;

/** Signale le retrait d'une permission qui n'est pas accordée au Profil. */
public final class PermissionNotGrantedException extends RuntimeException {

  public PermissionNotGrantedException(Profile profile, Permission permission) {
    super(
        "La permission "
            + permission.module()
            + "/"
            + permission.feature()
            + "/"
            + permission.action()
            + " n'est pas accordée au Profil "
            + profile);
  }
}
