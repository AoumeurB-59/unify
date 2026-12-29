package fr.unify.shared.infrastructure.rest;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Erreur d'API exposée avec un code stable ; les messages destinés à l'utilisateur sont localisés
 * côté client (français / arabe).
 */
@Schema(
    description =
        "Erreur d'API portant un code stable. Les messages localisés sont construits côté client"
            + " à partir de code et de details[].code.")
public record ApiError(
    @Schema(
            description = "Code stable de l'erreur.",
            allowableValues = {
              "VALIDATION_ERROR",
              "INVALID_REQUEST",
              "ACCESS_DENIED",
              "UNAUTHENTICATED",
              "ACCOUNT_NOT_FOUND",
              "PERSON_NOT_FOUND",
              "PERSON_EMAIL_ALREADY_EXISTS",
              "PROTECTED_PERMISSION",
              "PERMISSION_ALREADY_GRANTED",
              "PERMISSION_NOT_GRANTED",
              "ACCOUNT_ALREADY_EXISTS_FOR_PERSON",
              "ACCOUNT_CONFLICT",
              "INVITATION_ALREADY_ACCEPTED",
              "IDENTITY_PROVIDER_UNAVAILABLE",
              "PROFILE_ALREADY_ASSIGNED",
              "PROFILE_NOT_ASSIGNED",
              "PROFILE_NOT_FOUND",
              "PROFILE_IMMUTABLE",
              "PROFILE_UNDELETABLE",
              "PROFILE_ASSIGNED",
              "SELF_SERVICE_PROFILE_REQUIRED",
              "ACCOUNT_ALREADY_DISABLED",
              "ACCOUNT_ALREADY_ACTIVE",
              "PERSON_ANONYMIZED",
              "INVALID_EMAIL_CHANGE_TOKEN",
              "THEME_LABEL_ALREADY_EXISTS",
              "DESIGN_SYSTEM_THEME_NOT_FOUND",
              "THEME_DEFAULT"
            },
            requiredMode = Schema.RequiredMode.REQUIRED)
        String code,
    @Schema(
            description = "Message descriptif non localisé (journalisation, débogage).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String message,
    @Schema(
            description = "Détails par champ pour les erreurs de validation.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<FieldError> details) {

  public ApiError {
    details = details == null ? List.of() : List.copyOf(details);
  }

  public static ApiError of(String code, String message) {
    return new ApiError(code, message, List.of());
  }

  /** Détail d'erreur portant sur un champ, avec un code stable. */
  @Schema(description = "Erreur de validation d'un champ.")
  public record FieldError(
      @Schema(
              description = "Nom du champ concerné.",
              example = "email",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String field,
      @Schema(
              description = "Code stable de l'erreur de champ.",
              allowableValues = {
                "REQUIRED",
                "TOO_LONG",
                "INVALID_EMAIL",
                "INVALID_LANGUAGE",
                "INVALID_BIRTH_DATE",
                "OUT_OF_RANGE",
                "INVALID_PERIOD",
                "UNKNOWN_PERMISSION",
                "INVALID_PROFILE",
                "INVALID_COLOR",
                "NAME_ALREADY_EXISTS",
                "INVALID_THEME_CONFIG",
                "UNSUPPORTED_SCHEMA_VERSION"
              },
              requiredMode = Schema.RequiredMode.REQUIRED)
          String code) {}
}
