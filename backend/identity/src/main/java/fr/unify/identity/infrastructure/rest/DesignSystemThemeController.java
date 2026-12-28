package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.DeleteDesignSystemThemeUseCase;
import fr.unify.identity.application.ImportDesignSystemThemeUseCase;
import fr.unify.identity.application.ListDesignSystemFontsUseCase;
import fr.unify.identity.application.ListDesignSystemThemesUseCase;
import fr.unify.identity.application.SetDefaultDesignSystemThemeUseCase;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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
  private final ListDesignSystemFontsUseCase listDesignSystemFonts;
  private final ImportDesignSystemThemeUseCase importTheme;
  private final SetDefaultDesignSystemThemeUseCase setDefaultThemeUseCase;
  private final DeleteDesignSystemThemeUseCase deleteThemeUseCase;

  public DesignSystemThemeController(
      ListDesignSystemThemesUseCase listDesignSystemThemes,
      ListDesignSystemFontsUseCase listDesignSystemFonts,
      ImportDesignSystemThemeUseCase importTheme,
      SetDefaultDesignSystemThemeUseCase setDefaultTheme,
      DeleteDesignSystemThemeUseCase deleteTheme) {
    this.listDesignSystemThemes =
        Objects.requireNonNull(listDesignSystemThemes, "listDesignSystemThemes");
    this.listDesignSystemFonts =
        Objects.requireNonNull(listDesignSystemFonts, "listDesignSystemFonts");
    this.importTheme = Objects.requireNonNull(importTheme, "importTheme");
    this.setDefaultThemeUseCase = Objects.requireNonNull(setDefaultTheme, "setDefaultTheme");
    this.deleteThemeUseCase = Objects.requireNonNull(deleteTheme, "deleteTheme");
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
    return DesignSystemCatalogResponse.from(
        listDesignSystemThemes.publicCatalog(), listDesignSystemFonts.publicFonts());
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

  @Operation(
      operationId = "setDefaultDesignSystemTheme",
      summary = "Désigner le thème par défaut du design system",
      description =
          "Désigne un thème existant comme unique thème par défaut du catalogue et trace un"
              + " changement effectif dans le journal d'audit"
              + " (`DESIGN_SYSTEM_DEFAULT_THEME_CHANGED` avec `fromThemeKey` et `toThemeKey`)."
              + " Si le thème est déjà par défaut, l'opération est idempotente : réponse 204 sans"
              + " écriture ni audit. Exige la permission `identity/design-system/UPDATE`.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Thème désigné par défaut"),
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
        responseCode = "404",
        description = "Thème inconnu (`DESIGN_SYSTEM_THEME_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PutMapping("/themes/{key}/default")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void setDefaultTheme(
      @Parameter(description = "Clé stable du thème.") @PathVariable String key) {
    setDefaultThemeUseCase.setDefaultTheme(key);
  }

  @Operation(
      operationId = "deleteDesignSystemTheme",
      summary = "Supprimer un thème importé du design system",
      description =
          "Supprime un thème importé non défaut et trace la suppression dans le journal d'audit"
              + " (`DESIGN_SYSTEM_THEME_DELETED` avec `themeKey` et `label`). Un thème livré est"
              + " refusé (`THEME_BUILT_IN`) et le thème par défaut est refusé (`THEME_DEFAULT`)."
              + " Exige la permission `identity/design-system/UPDATE`.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Thème supprimé"),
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
        responseCode = "404",
        description = "Thème inconnu (`DESIGN_SYSTEM_THEME_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description =
            "Thème livré (`THEME_BUILT_IN`) ou thème par défaut (`THEME_DEFAULT`) non supprimable",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @DeleteMapping("/themes/{key}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteTheme(
      @Parameter(description = "Clé stable du thème.") @PathVariable String key) {
    deleteThemeUseCase.deleteTheme(key);
  }
}
