package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.PermissionMatrixChangeView;
import fr.unify.identity.domain.PermissionMatrixChange;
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
            description = "Prénom de l'auteur, absent si son Compte utilisateur a été supprimé.",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String actorFirstName,
    @Schema(
            description = "Nom de l'auteur, absent si son Compte utilisateur a été supprimé.",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String actorLastName,
    @Schema(
            description = "Identifiant pseudonymisé de la Personne auteur de la modification.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String personPseudonym,
    @Schema(
            description =
                "Code technique du Profil concerné (conservé même si le Profil a été supprimé).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String profile,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PermissionResponse permission,
    @Schema(
            description = "État de l'attribution avant la modification.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean grantedBefore,
    @Schema(
            description = "État de l'attribution après la modification.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean grantedAfter) {

  static PermissionMatrixChangeResponse from(PermissionMatrixChangeView view) {
    PermissionMatrixChange change = view.change();
    return new PermissionMatrixChangeResponse(
        change.id(),
        change.sequence(),
        change.occurredAt(),
        change.actor(),
        view.actorFirstName(),
        view.actorLastName(),
        change.personPseudonym(),
        change.profile(),
        PermissionResponse.from(change.permission()),
        change.grantedBefore(),
        change.grantedAfter());
  }
}
