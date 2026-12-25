package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.PermissionMatrixChangeViewPage;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Page d'entrées de l'historique des modifications de la matrice des permissions. */
@Schema(description = "Page de l'historique des modifications de la matrice des permissions.")
public record PermissionMatrixChangePageResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<PermissionMatrixChangeResponse> items,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) int page,
    @Schema(minimum = "1", maximum = "100", requiredMode = Schema.RequiredMode.REQUIRED) int size,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) long totalElements,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) int totalPages) {

  static PermissionMatrixChangePageResponse from(PermissionMatrixChangeViewPage page) {
    return new PermissionMatrixChangePageResponse(
        page.items().stream().map(PermissionMatrixChangeResponse::from).toList(),
        page.page(),
        page.size(),
        page.totalElements(),
        page.totalPages());
  }
}
