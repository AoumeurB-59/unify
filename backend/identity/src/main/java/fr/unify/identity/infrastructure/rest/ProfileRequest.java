package fr.unify.identity.infrastructure.rest;

import io.swagger.v3.oas.annotations.media.Schema;

/** Champs mutables soumis à la création ou à la modification d'un Profil. */
@Schema(
    description =
        "Métadonnées mutables d'un Profil : noms obligatoires FR/AR/EN, descriptions facultatives"
            + " FR/AR/EN, couleur de badge et MFA obligatoire.")
public record ProfileRequest(
    @Schema(
            description = "Nom en français (1 à 80 caractères après retrait des espaces).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String nameFr,
    @Schema(
            description = "Nom en arabe (1 à 80 caractères après retrait des espaces).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String nameAr,
    @Schema(
            description = "Nom en anglais (1 à 80 caractères après retrait des espaces).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String nameEn,
    @Schema(description = "Description facultative en français (500 caractères maximum).")
        String descriptionFr,
    @Schema(description = "Description facultative en arabe (500 caractères maximum).")
        String descriptionAr,
    @Schema(description = "Description facultative en anglais (500 caractères maximum).")
        String descriptionEn,
    @Schema(
            description = "Variante de badge du design system (`neutral` par défaut).",
            allowableValues = {"neutral", "primary", "info", "success", "warning", "danger"})
        String color,
    @Schema(description = "MFA obligatoire pour les Comptes portant ce Profil (`true` par défaut).")
        Boolean mfaRequired) {}
