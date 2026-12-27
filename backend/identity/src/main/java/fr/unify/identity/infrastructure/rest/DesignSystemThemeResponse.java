package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.domain.DesignSystemTheme;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Représentation REST d'un thème du catalogue du design system. */
@Schema(description = "Thème du catalogue du design system.")
public record DesignSystemThemeResponse(
    @Schema(
            description = "Clé stable du thème (UUID pour un thème importé).",
            example = "papier-encre",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String key,
    @Schema(
            description = "Libellé affiché du thème.",
            example = "Papier & Encre",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String label,
    @Schema(
            description = "Indique un thème livré avec l'application (non supprimable).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean builtIn,
    @Schema(
            description = "Indique le thème désigné par défaut du catalogue.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean isDefault,
    @Schema(
            description = "Document JSON de surcharge du schéma v1 (objet JSON).",
            type = "object",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Map<String, Object> config) {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final TypeReference<Map<String, Object>> OBJECT = new TypeReference<>() {};

  static DesignSystemThemeResponse from(DesignSystemTheme theme) {
    return new DesignSystemThemeResponse(
        theme.key(), theme.label(), theme.builtIn(), theme.isDefault(), parseConfig(theme));
  }

  private static Map<String, Object> parseConfig(DesignSystemTheme theme) {
    Map<String, Object> parsed = JSON.readValue(theme.config(), OBJECT);
    if (parsed == null) {
      throw new IllegalStateException(
          "La configuration du thème " + theme.key() + " n'est pas un objet JSON");
    }
    return parsed;
  }
}
