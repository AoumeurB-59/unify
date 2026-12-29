package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.GetPermissionMatrixUseCase;
import fr.unify.identity.application.ListPermissionMatrixChangesUseCase;
import fr.unify.identity.application.UpdatePermissionMatrixUseCase;
import fr.unify.shared.domain.PermissionAction;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Matrice des permissions",
    description = "Consultation et modification de la matrice Profil → permissions.")
@RestController
@RequestMapping("/api/v1/permission-matrix")
public class PermissionMatrixController {

  private final GetPermissionMatrixUseCase getMatrix;
  private final UpdatePermissionMatrixUseCase updateMatrix;
  private final ListPermissionMatrixChangesUseCase listChanges;

  public PermissionMatrixController(
      GetPermissionMatrixUseCase getMatrix,
      UpdatePermissionMatrixUseCase updateMatrix,
      ListPermissionMatrixChangesUseCase listChanges) {
    this.getMatrix = Objects.requireNonNull(getMatrix, "getMatrix");
    this.updateMatrix = Objects.requireNonNull(updateMatrix, "updateMatrix");
    this.listChanges = Objects.requireNonNull(listChanges, "listChanges");
  }

  @Operation(
      operationId = "getPermissionMatrix",
      summary = "Consulter la matrice des permissions",
      description =
          "Retourne les permissions accordées à tous les Profils du catalogue (intégrés dans"
              + " l'ordre canonique puis personnalisés par date de création), leurs droits"
              + " effectifs et le catalogue complet des permissions déclarées (avec l'indication"
              + " `removable`). Exige la permission `identity/permission-matrix/READ`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Matrice et catalogue des permissions",
        content = @Content(schema = @Schema(implementation = PermissionMatrixResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/permission-matrix/READ` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping
  public PermissionMatrixResponse get() {
    return PermissionMatrixResponse.from(getMatrix.get());
  }

  @Operation(
      operationId = "getProfileEffectivePermissions",
      summary = "Consulter les droits effectifs d'un Profil",
      description =
          "Retourne les droits effectifs d'un Profil (union des permissions qui lui sont accordées"
              + " par la matrice). Exige la permission `identity/permission-matrix/READ`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Droits effectifs du Profil",
        content = @Content(schema = @Schema(implementation = EffectivePermissionsResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Code de Profil inconnu (`PROFILE_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/permission-matrix/READ` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping("/profiles/{profile}/effective-permissions")
  public EffectivePermissionsResponse effectivePermissions(
      @Parameter(description = "Code technique du Profil.") @PathVariable String profile) {
    return EffectivePermissionsResponse.from(getMatrix.getEffective(profile));
  }

  @Operation(
      operationId = "grantProfilePermission",
      summary = "Attribuer une permission à un Profil",
      description =
          "Attribue une permission du catalogue à un Profil. La modification est historisée et"
              + " tracée dans le journal d'audit. Exige la permission"
              + " `identity/permission-matrix/UPDATE`. Une permission inconnue est refusée (400"
              + " `UNKNOWN_PERMISSION`).")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Permission attribuée ; permissions mises à jour du Profil",
        content = @Content(schema = @Schema(implementation = ProfilePermissionsResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Permission inconnue (`VALIDATION_ERROR`, `details[].code=UNKNOWN_PERMISSION`) ou"
                + " requête mal formée (`INVALID_REQUEST`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/permission-matrix/UPDATE` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Code de Profil inconnu (`PROFILE_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Permission déjà accordée (`PERMISSION_ALREADY_GRANTED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping("/profiles/{profile}/permissions")
  @ResponseStatus(HttpStatus.CREATED)
  public ProfilePermissionsResponse grant(
      @Parameter(description = "Code technique du Profil bénéficiaire.") @PathVariable
          String profile,
      @RequestBody GrantPermissionRequest request) {
    return ProfilePermissionsResponse.from(
        updateMatrix.grant(profile, request.module(), request.feature(), request.action()));
  }

  @Operation(
      operationId = "revokeProfilePermission",
      summary = "Retirer une permission à un Profil",
      description =
          "Retire une permission du catalogue à un Profil. Une permission nécessaire au"
              + " fonctionnement du module identité ne peut pas être retirée (409"
              + " `PROTECTED_PERMISSION`). La modification est historisée et tracée dans le journal"
              + " d'audit. Exige la permission `identity/permission-matrix/UPDATE`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Permission retirée ; permissions mises à jour du Profil",
        content = @Content(schema = @Schema(implementation = ProfilePermissionsResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Permission inconnue (`VALIDATION_ERROR`, `details[].code=UNKNOWN_PERMISSION`) ou"
                + " paramètres mal formés (`INVALID_REQUEST`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/permission-matrix/UPDATE` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Code de Profil inconnu (`PROFILE_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description =
            "Permission protégée (`PROTECTED_PERMISSION`) ou non accordée"
                + " (`PERMISSION_NOT_GRANTED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @DeleteMapping("/profiles/{profile}/permissions/{module}/{feature}/{action}")
  public ProfilePermissionsResponse revoke(
      @Parameter(description = "Code technique du Profil concerné.") @PathVariable String profile,
      @Parameter(description = "Module de la permission.") @PathVariable String module,
      @Parameter(description = "Fonctionnalité de la permission.") @PathVariable String feature,
      @Parameter(description = "Action de la permission.") @PathVariable PermissionAction action) {
    return ProfilePermissionsResponse.from(updateMatrix.revoke(profile, module, feature, action));
  }

  @Operation(
      operationId = "listPermissionMatrixChanges",
      summary = "Consulter l'historique des modifications de la matrice",
      description =
          "Retourne les modifications de la matrice triées de la plus récente à la plus ancienne,"
              + " avec l'état avant/après, l'auteur et la date. Exige la permission"
              + " `identity/permission-matrix/READ`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Page de l'historique des modifications",
        content =
            @Content(schema = @Schema(implementation = PermissionMatrixChangePageResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Paramètres de pagination invalides (`VALIDATION_ERROR`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/permission-matrix/READ` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping("/history")
  public PermissionMatrixChangePageResponse history(
      @Parameter(
              description = "Numéro de page, à partir de 0",
              schema = @Schema(type = "integer", minimum = "0"))
          @RequestParam(defaultValue = "0")
          int page,
      @Parameter(
              description = "Taille de page, de 1 à 100",
              schema = @Schema(type = "integer", minimum = "1", maximum = "100"))
          @RequestParam(defaultValue = "20")
          int size) {
    return PermissionMatrixChangePageResponse.from(listChanges.list(page, size));
  }
}
