package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;

/** Signale l'attribution d'une permission déjà accordée au Profil. */
public final class PermissionAlreadyGrantedException extends RuntimeException {

  public PermissionAlreadyGrantedException(Profile profile, Permission permission) {
    super(
        "La permission "
            + permission.module()
            + "/"
            + permission.feature()
            + "/"
            + permission.action()
            + " est déjà accordée au Profil "
            + profile);
  }
}
