package fr.unify.identity.infrastructure.rest;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/** Représentation REST (documentation OpenAPI) de la demande d'import d'un thème. */
@Schema(description = "Demande d'import d'un thème du catalogue du design system.")
public record DesignSystemThemeImportRequest(
    @Schema(
            description = "Libellé unique du thème (espaces retirés, 1 à 100 caractères).",
            example = "Océan",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String label,
    @Schema(
            description =
                "Document JSON de surcharge du schéma v1 (objet JSON, 65 536 caractères maximum"
                    + " après sérialisation).",
            type = "object",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Map<String, Object> config) {}
