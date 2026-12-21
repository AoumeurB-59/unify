package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Représentation REST d'un Compte utilisateur rattaché à une Personne. */
@Schema(description = "Compte utilisateur d'une Personne : état, invitation et Profils cumulés.")
public record UserAccountResponse(
    @Schema(format = "uuid", requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
    @Schema(format = "uuid", requiredMode = Schema.RequiredMode.REQUIRED) UUID personId,
    @Schema(description = "État du compte.", requiredMode = Schema.RequiredMode.REQUIRED)
        AccountStatus status,
    @Schema(
            description = "État de l'invitation : en attente ou acceptée.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        InvitationStatus invitationStatus,
    @Schema(
            description =
                "Profils attribués au compte, triés ; inclut toujours le Profil self-service"
                    + " Élève / Adhérent.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<Profile> profiles,
    @Schema(
            format = "date-time",
            description = "Date/heure de création du compte (UTC).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {

  static UserAccountResponse from(UserAccount account) {
    return new UserAccountResponse(
        account.id(),
        account.personId(),
        account.status(),
        account.invitationStatus(),
        List.copyOf(account.profiles()),
        account.createdAt());
  }
}
