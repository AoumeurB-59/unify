package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.domain.Profile;
import io.swagger.v3.oas.annotations.media.Schema;

/** Métadonnées d'affichage d'un Profil porté par le Compte utilisateur (réponse {@code /me}). */
@Schema(description = "Métadonnées d'affichage trilingues et couleur d'un Profil du compte.")
public record ProfileDetailsResponse(
    @Schema(description = "Code technique du Profil.", requiredMode = Schema.RequiredMode.REQUIRED)
        String code,
    @Schema(description = "Nom en français.", requiredMode = Schema.RequiredMode.REQUIRED)
        String nameFr,
    @Schema(description = "Nom en arabe.", requiredMode = Schema.RequiredMode.REQUIRED)
        String nameAr,
    @Schema(description = "Nom en anglais.", requiredMode = Schema.RequiredMode.REQUIRED)
        String nameEn,
    @Schema(
            description = "Description facultative en français (`null` si absente).",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String descriptionFr,
    @Schema(
            description = "Description facultative en arabe (`null` si absente).",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String descriptionAr,
    @Schema(
            description = "Description facultative en anglais (`null` si absente).",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String descriptionEn,
    @Schema(
            description = "Variante de badge du design system.",
            allowableValues = {"neutral", "primary", "info", "success", "warning", "danger"},
            requiredMode = Schema.RequiredMode.REQUIRED)
        String color) {

  static ProfileDetailsResponse from(Profile profile) {
    return new ProfileDetailsResponse(
        profile.code(),
        profile.nameFr(),
        profile.nameAr(),
        profile.nameEn(),
        profile.descriptionFr(),
        profile.descriptionAr(),
        profile.descriptionEn(),
        profile.color().value());
  }
}
