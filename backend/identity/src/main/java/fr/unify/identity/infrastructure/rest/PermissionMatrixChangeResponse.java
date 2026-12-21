package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.domain.PermissionMatrixChange;
import fr.unify.identity.domain.Profile;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Représentation REST d'une modification historisée de la matrice des permissions. */
@Schema(description = "Modification historisée de la matrice Profil → permissions.")
public record PermissionMatrixChangeResponse(
    @Schema(format = "uuid", requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
    @Schema(description = "Numéro de séquence croissant.", minimum = "1") long sequence,
    @Schema(format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED) Instant occurredAt,
    @Schema(
            description = "Sujet Keycloak de l'auteur de la modification.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String actor,
    @Schema(
            description = "Identifiant pseudonymisé de la Personne auteur de la modification.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String personPseudonym,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Profile profile,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PermissionResponse permission,
    @Schema(
            description = "État de l'attribution avant la modification.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean grantedBefore,
    @Schema(
            description = "État de l'attribution après la modification.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean grantedAfter) {

  static PermissionMatrixChangeResponse from(PermissionMatrixChange change) {
    return new PermissionMatrixChangeResponse(
        change.id(),
        change.sequence(),
        change.occurredAt(),
        change.actor(),
        change.personPseudonym(),
        change.profile(),
        PermissionResponse.from(change.permission()),
        change.grantedBefore(),
        change.grantedAfter());
  }
}
