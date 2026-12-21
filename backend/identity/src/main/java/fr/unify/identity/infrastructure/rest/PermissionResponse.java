package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Représentation REST d'une permission du catalogue. */
@Schema(description = "Permission du catalogue (module, fonctionnalité, action).")
public record PermissionResponse(
    @Schema(
            description = "Module déclarant la permission.",
            example = "identity",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String module,
    @Schema(
            description = "Fonctionnalité du module.",
            example = "permission-matrix",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String feature,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PermissionAction action,
    @Schema(
            description =
                "Indique si la permission peut être retirée de la matrice. Vaut false pour une"
                    + " permission nécessaire au fonctionnement du module identité.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean removable) {

  static PermissionResponse from(Permission permission) {
    return new PermissionResponse(
        permission.module(),
        permission.feature(),
        permission.action(),
        !IdentityPermissions.isProtected(permission));
  }

  static List<PermissionResponse> from(List<Permission> permissions) {
    return permissions.stream().map(PermissionResponse::from).toList();
  }
}
