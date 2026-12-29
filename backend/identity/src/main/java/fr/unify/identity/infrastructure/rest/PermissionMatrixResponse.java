package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.PermissionMatrixView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Représentation REST de la matrice Profil → permissions et du catalogue déclaré. */
@Schema(description = "Matrice Profil → permissions et catalogue des permissions déclarées.")
public record PermissionMatrixResponse(
    @Schema(
            description =
                "Permissions et droits effectifs de tous les Profils du catalogue, dans l'ordre"
                    + " de la liste des Profils.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<ProfilePermissionsResponse> profiles,
    @Schema(
            description = "Catalogue complet des permissions déclarées par les modules.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<PermissionResponse> catalog) {

  static PermissionMatrixResponse from(PermissionMatrixView view) {
    return new PermissionMatrixResponse(
        view.profiles().stream().map(ProfilePermissionsResponse::from).toList(),
        PermissionResponse.from(view.catalog()));
  }
}
