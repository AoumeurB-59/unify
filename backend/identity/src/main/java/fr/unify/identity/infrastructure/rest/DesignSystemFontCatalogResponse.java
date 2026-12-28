package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.DesignSystemFontView;
import io.swagger.v3.oas.annotations.media.Schema;

/** Représentation REST d'une police dans le catalogue public du design system. */
@Schema(description = "Police du catalogue public du design system.")
public record DesignSystemFontCatalogResponse(
    @Schema(
            description = "Clé stable de la police.",
            example = "manrope",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String key,
    @Schema(
            description = "Libellé affiché de la police.",
            example = "Manrope",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String label,
    @Schema(
            description = "Catégorie typographique de la police (`latin`, `arabic` ou `mono`).",
            example = "latin",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String category,
    @Schema(
            description = "Indique une police livrée avec le build Web (non stockée en base).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean builtIn,
    @Schema(
            description =
                "Version de cache : préfixe du SHA-256 du fichier, ou version fixe pour une"
                    + " police livrée.",
            example = "3f2a9c1b7de4",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String version) {

  static DesignSystemFontCatalogResponse from(DesignSystemFontView view) {
    return new DesignSystemFontCatalogResponse(
        view.key(), view.label(), view.category(), view.builtIn(), view.version());
  }
}
