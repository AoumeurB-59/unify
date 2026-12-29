package fr.unify.identity.infrastructure.rest;

import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import io.swagger.v3.oas.annotations.media.Schema;

/** Permission effective d'un Compte utilisateur, au format module / fonctionnalité / action. */
@Schema(description = "Permission effective du Compte utilisateur.")
public record EffectivePermissionResponse(
    @Schema(
            description = "Module déclarant la permission.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String module,
    @Schema(description = "Fonctionnalité du module.", requiredMode = Schema.RequiredMode.REQUIRED)
        String feature,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PermissionAction action) {

  static EffectivePermissionResponse from(Permission permission) {
    return new EffectivePermissionResponse(
        permission.module(), permission.feature(), permission.action());
  }
}
