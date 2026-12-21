package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;

/**
 * Signale la tentative de retirer une permission nécessaire au fonctionnement du module identity.
 */
public final class ProtectedPermissionException extends RuntimeException {

  public ProtectedPermissionException(Profile profile, Permission permission) {
    super(
        "La permission "
            + permission.module()
            + "/"
            + permission.feature()
            + "/"
            + permission.action()
            + " est nécessaire au fonctionnement du module identité et ne peut pas être retirée"
            + " du Profil "
            + profile);
  }
}
