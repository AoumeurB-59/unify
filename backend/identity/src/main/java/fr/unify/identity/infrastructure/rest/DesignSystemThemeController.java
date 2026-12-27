package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.ImportDesignSystemThemeUseCase;
import fr.unify.identity.application.ListDesignSystemThemesUseCase;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Design system",
    description = "Catalogue public et administration des thèmes du design system.")
@RestController
@RequestMapping("/api/v1/design-system")
public class DesignSystemThemeController {

  private final ListDesignSystemThemesUseCase listDesignSystemThemes;
  private final ImportDesignSystemThemeUseCase importTheme;

  public DesignSystemThemeController(
      ListDesignSystemThemesUseCase listDesignSystemThemes,
      ImportDesignSystemThemeUseCase importTheme) {
    this.listDesignSystemThemes =
        Objects.requireNonNull(listDesignSystemThemes, "listDesignSystemThemes");
    this.importTheme = Objects.requireNonNull(importTheme, "importTheme");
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
    return DesignSystemCatalogResponse.from(listDesignSystemThemes.publicCatalog());
  }

  @Operation(
      operationId = "listDesignSystemThemes",
      summary = "Consulter la liste d'administration des thèmes du design system",
      description =
          "Retourne tous les thèmes du catalogue (livrés puis importés, triés par libellé). Exige"
              + " la permission `identity/design-system/READ`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Liste d'administration des thèmes du design system",
        content =
            @Content(
                array =
                    @io.swagger.v3.oas.annotations.media.ArraySchema(
                        schema = @Schema(implementation = DesignSystemThemeResponse.class)))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton d'accès absent ou invalide (`UNAUTHENTICATED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/design-system/READ` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping("/themes")
  public List<DesignSystemThemeResponse> listThemes() {
    return listDesignSystemThemes.listForAdministration().stream()
        .map(DesignSystemThemeResponse::from)
        .toList();
  }

  @Operation(
      operationId = "importDesignSystemTheme",
      summary = "Importer un thème du design system",
      description =
          "Importe un nouveau thème (`label`, `config` JSON objet de surcharge du schéma v1) et"
              + " trace l'import dans le journal d'audit. Exige la permission"
              + " `identity/design-system/UPDATE`, vérifiée avant tout contrôle de format. Le"
              + " libellé est unique sans tenir compte de la casse ; la configuration est stockée"
              + " en JSONB. Réponse 201 avec le thème créé (clé UUID, `builtIn=false`,"
              + " `isDefault=false`).")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Thème importé",
        content = @Content(schema = @Schema(implementation = DesignSystemThemeResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Enveloppe invalide (`VALIDATION_ERROR` : `REQUIRED`, `TOO_LONG`,"
                + " `INVALID_THEME_CONFIG`, `UNSUPPORTED_SCHEMA_VERSION`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton d'accès absent ou invalide (`UNAUTHENTICATED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/design-system/UPDATE` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Libellé déjà utilisé (`THEME_LABEL_ALREADY_EXISTS`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping("/themes")
  @ResponseStatus(HttpStatus.CREATED)
  public DesignSystemThemeResponse importTheme(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Libellé et configuration JSON du thème à importer.",
              required = true,
              content =
                  @Content(schema = @Schema(implementation = DesignSystemThemeImportRequest.class)))
          @RequestBody(required = false)
          String rawBody) {
    return DesignSystemThemeResponse.from(importTheme.importTheme(rawBody));
  }
}
