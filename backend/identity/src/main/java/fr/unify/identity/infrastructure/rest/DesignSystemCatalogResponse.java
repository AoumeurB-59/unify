package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.DesignSystemFontView;
import fr.unify.identity.application.DesignSystemThemeCatalogView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Représentation REST du catalogue public des thèmes et des polices du design system. */
@Schema(description = "Catalogue public des thèmes et des polices du design system.")
public record DesignSystemCatalogResponse(
    @Schema(
            description = "Clé du thème par défaut du catalogue (`null` si aucun défaut).",
            example = "papier-encre",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String defaultThemeKey,
    @Schema(
            description = "Thèmes livrés puis importés, triés par libellé.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<DesignSystemThemeResponse> themes,
    @Schema(
            description = "Polices livrées puis importées, triées par libellé.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<DesignSystemFontCatalogResponse> fonts) {

  static DesignSystemCatalogResponse from(
      DesignSystemThemeCatalogView view, List<DesignSystemFontView> fonts) {
    return new DesignSystemCatalogResponse(
        view.defaultThemeKey(),
        view.themes().stream().map(DesignSystemThemeResponse::from).toList(),
        fonts.stream().map(DesignSystemFontCatalogResponse::from).toList());
  }
}
