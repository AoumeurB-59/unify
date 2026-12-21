package fr.unify.shared.domain;

/** Actions permises sur une fonctionnalité d'un module (ADR 0021). */
public enum PermissionAction {
  READ,
  CREATE,
  UPDATE,
  DELETE,
  VALIDATE,
  EXPORT
}
