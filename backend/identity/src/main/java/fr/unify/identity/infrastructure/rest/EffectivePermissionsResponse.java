package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.EffectivePermissionsView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Représentation REST des droits effectifs d'un Profil. */
@Schema(description = "Droits effectifs d'un Profil donné.")
public record EffectivePermissionsResponse(
    @Schema(description = "Code technique du Profil.", requiredMode = Schema.RequiredMode.REQUIRED)
        String profile,
    @Schema(
            description = "Permissions effectivement accordées au Profil, triées.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<PermissionResponse> effectivePermissions) {

  static EffectivePermissionsResponse from(EffectivePermissionsView view) {
    return new EffectivePermissionsResponse(
        view.profile(), PermissionResponse.from(view.effectivePermissions()));
  }
}
