package fr.unify.identity.application;

/**
 * Champs mutables soumis pour la création ou la modification d'un Profil. Les champs absents sont
 * laissés à {@code null} afin que la validation et les valeurs par défaut s'appliquent.
 */
public record ProfileInput(
    String nameFr,
    String nameAr,
    String nameEn,
    String descriptionFr,
    String descriptionAr,
    String descriptionEn,
    String color,
    Boolean mfaRequired) {}
