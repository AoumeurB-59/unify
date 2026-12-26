package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.MyProfile;
import fr.unify.identity.domain.Profile;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Représentation REST du profil de l'utilisateur authentifié. */
@Schema(
    description =
        "Profil de l'utilisateur authentifié : identité, e-mail, téléphone facultatif, demande de"
            + " changement d'e-mail en attente et Profils cumulés.")
public record MyProfileResponse(
    @Schema(format = "uuid", requiredMode = Schema.RequiredMode.REQUIRED) UUID personId,
    @Schema(description = "Nom de famille.", requiredMode = Schema.RequiredMode.REQUIRED)
        String lastName,
    @Schema(description = "Prénom.", requiredMode = Schema.RequiredMode.REQUIRED) String firstName,
    @Schema(format = "date", requiredMode = Schema.RequiredMode.REQUIRED) LocalDate birthDate,
    @Schema(format = "email", requiredMode = Schema.RequiredMode.REQUIRED) String email,
    @Schema(
            description = "Téléphone facultatif (non renseigné si `null`).",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String phone,
    @Schema(
            description =
                "Adresse e-mail cible d'une demande en attente de vérification (`null` si aucune"
                    + " demande en attente).",
            format = "email",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String pendingEmail,
    @Schema(
            description =
                "Échéance de la demande de changement d'e-mail en attente (`null` si aucune"
                    + " demande en attente).",
            format = "date-time",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        Instant pendingEmailExpiresAt,
    @Schema(
            description =
                "Profils attribués au compte, triés ; inclut toujours le Profil self-service"
                    + " Élève / Adhérent.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<Profile> profiles) {

  static MyProfileResponse from(MyProfile profile) {
    return new MyProfileResponse(
        profile.personId(),
        profile.lastName(),
        profile.firstName(),
        profile.birthDate(),
        profile.email(),
        profile.phone(),
        profile.pendingEmail(),
        profile.pendingEmailExpiresAt(),
        List.copyOf(profile.profiles()));
  }
}
