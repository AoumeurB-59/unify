package fr.unify.identity.infrastructure.rest;

import fr.unify.shared.domain.PermissionAction;
import io.swagger.v3.oas.annotations.media.Schema;

/** Corps de la requête d'attribution d'une permission à un Profil. */
@Schema(description = "Permission du catalogue à attribuer à un Profil.")
public record GrantPermissionRequest(
    @Schema(
            description = "Module déclarant la permission.",
            example = "person",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String module,
    @Schema(
            description = "Fonctionnalité du module.",
            example = "person",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String feature,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PermissionAction action) {}
