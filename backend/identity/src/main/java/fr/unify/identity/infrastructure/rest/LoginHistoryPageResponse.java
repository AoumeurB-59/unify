package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.AuditPageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Page de l'historique des connexions de l'utilisateur authentifié. */
@Schema(description = "Page de l'historique des connexions de l'utilisateur authentifié.")
public record LoginHistoryPageResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LoginHistoryEntryResponse> items,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) int page,
    @Schema(minimum = "1", maximum = "100", requiredMode = Schema.RequiredMode.REQUIRED) int size,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) long totalElements,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) int totalPages) {

  static LoginHistoryPageResponse from(AuditPageResult result) {
    List<LoginHistoryEntryResponse> items =
        result.items().stream().map(LoginHistoryEntryResponse::from).toList();
    return new LoginHistoryPageResponse(
        items, result.page(), result.size(), result.totalElements(), result.totalPages());
  }
}
