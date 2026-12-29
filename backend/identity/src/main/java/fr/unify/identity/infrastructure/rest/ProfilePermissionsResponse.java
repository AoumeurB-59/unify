package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.ProfilePermissionsView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Représentation REST des permissions d'un Profil et de ses droits effectifs. */
@Schema(description = "Permissions accordées à un Profil et droits effectifs associés.")
public record ProfilePermissionsResponse(
    @Schema(description = "Code technique du Profil.", requiredMode = Schema.RequiredMode.REQUIRED)
        String profile,
    @Schema(
            description = "Permissions accordées au Profil par la matrice, triées.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<PermissionResponse> permissions,
    @Schema(
            description = "Droits effectifs du Profil (union de ses permissions), triés.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<PermissionResponse> effectivePermissions) {

  static ProfilePermissionsResponse from(ProfilePermissionsView view) {
    return new ProfilePermissionsResponse(
        view.profile(),
        PermissionResponse.from(view.permissions()),
        PermissionResponse.from(view.effectivePermissions()));
  }
}
