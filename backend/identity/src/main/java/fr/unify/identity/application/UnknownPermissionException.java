package fr.unify.identity.application;

import fr.unify.shared.domain.PermissionAction;

/** Signale une permission absente du catalogue déclaré par les modules. */
public final class UnknownPermissionException extends RuntimeException {

  public UnknownPermissionException(String module, String feature, PermissionAction action) {
    super("Permission inconnue du catalogue : " + module + "/" + feature + "/" + action);
  }
}
