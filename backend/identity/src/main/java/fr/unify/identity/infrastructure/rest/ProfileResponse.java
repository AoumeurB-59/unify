package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.ProfileView;
import fr.unify.identity.domain.Profile;
import io.swagger.v3.oas.annotations.media.Schema;

/** Représentation REST d'un Profil du catalogue avec ses métadonnées et son nombre de porteurs. */
@Schema(
    description = "Profil du catalogue : noms et descriptions trilingues, couleur, MFA et portée.")
public record ProfileResponse(
    @Schema(
            description = "Code technique immuable du Profil.",
            example = "ADMINISTRATEUR",
            requiredMode = Schema.RequiredMode.REQUIRED)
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
        String color,
    @Schema(description = "MFA obligatoire pour les Comptes portant ce Profil.")
        boolean mfaRequired,
    @Schema(description = "Profil intégré livré avec l'application.") boolean builtIn,
    @Schema(description = "Profil entièrement figé et non modifiable (Administrateur).")
        boolean immutable,
    @Schema(description = "Nombre de Comptes utilisateur portant ce Profil.") long accountCount) {

  static ProfileResponse from(ProfileView view) {
    Profile profile = view.profile();
    return new ProfileResponse(
        profile.code(),
        profile.nameFr(),
        profile.nameAr(),
        profile.nameEn(),
        profile.descriptionFr(),
        profile.descriptionAr(),
        profile.descriptionEn(),
        profile.color().value(),
        profile.mfaRequired(),
        profile.builtIn(),
        profile.immutable(),
        view.accountCount());
  }
}
