package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.ListAuditEntriesUseCase;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Journal d'audit", description = "Consultation du journal d'audit append-only.")
@RestController
@RequestMapping("/api/v1/audit-log")
public class AuditLogController {

  private final ListAuditEntriesUseCase listAuditEntries;

  public AuditLogController(ListAuditEntriesUseCase listAuditEntries) {
    this.listAuditEntries = Objects.requireNonNull(listAuditEntries, "listAuditEntries");
  }

  @Operation(
      operationId = "listAuditEntries",
      summary = "Consulter le journal d'audit",
      description =
          "Retourne les écritures du journal d'audit triées de la plus récente à la plus ancienne."
              + " Filtre par période (`from` inclus, `to` exclu, instants ISO 8601), type"
              + " d'événement, Personne cible exacte (`personId`, UUID résolu en identifiant"
              + " pseudonymisé) et recherche libre (`search`, nom, prénom ou UUID d'un acteur ou"
              + " d'une cible). Exige la permission `identity/audit/READ` (détenue par le seul"
              + " Profil Administrateur au lot 1).")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Page d'écritures d'audit",
        content = @Content(schema = @Schema(implementation = AuditEntryPageResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Paramètres invalides (`VALIDATION_ERROR` ou `INVALID_REQUEST`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/audit/READ` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping
  public AuditEntryPageResponse list(
      @Parameter(
              description = "Début de période inclus (ISO 8601, ex. 2026-12-21T00:00:00Z)",
              schema = @Schema(type = "string", format = "date-time"))
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @Parameter(
              description = "Fin de période exclue (ISO 8601, ex. 2026-12-22T00:00:00Z)",
              schema = @Schema(type = "string", format = "date-time"))
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @Parameter(description = "Type d'événement d'audit") @RequestParam(required = false)
          AuditEventType eventType,
      @Parameter(
              description =
                  "Identifiant UUID de la Personne référencée" + " (filtre exact sur la cible)")
          @RequestParam(required = false)
          UUID personId,
      @Parameter(
              description =
                  "Recherche par nom, prénom ou identifiant UUID d'une Personne"
                      + " actrice ou cible")
          @RequestParam(required = false)
          String search,
      @Parameter(
              description = "Numéro de page, à partir de 0",
              schema = @Schema(type = "integer", minimum = "0"))
          @RequestParam(defaultValue = "0")
          int page,
      @Parameter(
              description = "Taille de page, de 1 à 100",
              schema = @Schema(type = "integer", minimum = "1", maximum = "100"))
          @RequestParam(defaultValue = "20")
          int size) {
    return AuditEntryPageResponse.from(
        listAuditEntries.list(page, size, from, to, eventType, personId, search));
  }
}
