package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.DesignSystemThemeCatalogView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Représentation REST du catalogue public des thèmes du design system. */
@Schema(description = "Catalogue public des thèmes du design system.")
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
        List<DesignSystemThemeResponse> themes) {

  static DesignSystemCatalogResponse from(DesignSystemThemeCatalogView view) {
    return new DesignSystemCatalogResponse(
        view.defaultThemeKey(),
        view.themes().stream().map(DesignSystemThemeResponse::from).toList());
  }
}
