package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.ListDesignSystemThemesUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Objects;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Design system", description = "Catalogue public des thèmes du design system.")
@RestController
@RequestMapping("/api/v1/design-system")
public class DesignSystemThemeController {

  private final ListDesignSystemThemesUseCase listThemes;

  public DesignSystemThemeController(ListDesignSystemThemesUseCase listThemes) {
    this.listThemes = Objects.requireNonNull(listThemes, "listThemes");
  }

  @Operation(
      operationId = "getDesignSystemCatalog",
      summary = "Consulter le catalogue public des thèmes du design system",
      description =
          "Endpoint public, sans authentification : retourne la clé du thème par défaut et la"
              + " liste des thèmes du catalogue (`key`, `label`, `builtIn`, `isDefault`,"
              + " `config`), thèmes livrés puis importés triés par libellé. Chaque `config` est un"
              + " objet JSON de surcharge du schéma v1, fusionné avec les défauts du code par le"
              + " client.")
  @SecurityRequirements
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Catalogue public des thèmes du design system",
        content = @Content(schema = @Schema(implementation = DesignSystemCatalogResponse.class)))
  })
  @GetMapping("/catalog")
  public DesignSystemCatalogResponse catalog() {
    return DesignSystemCatalogResponse.from(listThemes.publicCatalog());
  }
}
