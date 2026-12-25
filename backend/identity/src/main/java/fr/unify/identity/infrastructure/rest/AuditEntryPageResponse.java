package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.AuditEntryViewPage;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Page d'écritures du journal d'audit renvoyée par l'API. */
@Schema(description = "Page d'écritures du journal d'audit.")
public record AuditEntryPageResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<AuditEntryResponse> items,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) int page,
    @Schema(minimum = "1", maximum = "100", requiredMode = Schema.RequiredMode.REQUIRED) int size,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) long totalElements,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) int totalPages) {

  static AuditEntryPageResponse from(AuditEntryViewPage result) {
    List<AuditEntryResponse> items = result.items().stream().map(AuditEntryResponse::from).toList();
    return new AuditEntryPageResponse(
        items, result.page(), result.size(), result.totalElements(), result.totalPages());
  }
}
