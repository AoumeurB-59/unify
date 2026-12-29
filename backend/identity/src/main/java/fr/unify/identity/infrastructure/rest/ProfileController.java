package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.GetProfileUseCase;
import fr.unify.identity.application.ListProfilesUseCase;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Objects;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Profils", description = "Catalogue des Profils intégrés et personnalisés.")
@RestController
@RequestMapping("/api/v1/profiles")
public class ProfileController {

  private final ListProfilesUseCase listProfiles;
  private final GetProfileUseCase getProfile;

  public ProfileController(ListProfilesUseCase listProfiles, GetProfileUseCase getProfile) {
    this.listProfiles = Objects.requireNonNull(listProfiles, "listProfiles");
    this.getProfile = Objects.requireNonNull(getProfile, "getProfile");
  }

  @Operation(
      operationId = "listProfiles",
      summary = "Lister les Profils",
      description =
          "Retourne tous les Profils du catalogue : les cinq Profils intégrés dans l'ordre"
              + " canonique, puis les Profils personnalisés par date de création, avec leurs"
              + " noms et descriptions trilingues, leur couleur, la règle MFA, les indicateurs"
              + " `builtIn` et `immutable` et leur nombre de Comptes utilisateur porteurs. Exige"
              + " la permission `identity/profile/READ`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Catalogue complet des Profils",
        content =
            @Content(
                array = @ArraySchema(schema = @Schema(implementation = ProfileResponse.class)))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/profile/READ` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping
  public List<ProfileResponse> list() {
    return listProfiles.list().stream().map(ProfileResponse::from).toList();
  }

  @Operation(
      operationId = "getProfile",
      summary = "Consulter le détail d'un Profil",
      description =
          "Retourne le détail du Profil identifié par son code technique, avec ses métadonnées"
              + " trilingues, sa couleur, la règle MFA, les indicateurs `builtIn` et `immutable`"
              + " et son nombre de Comptes utilisateur porteurs. Exige la permission"
              + " `identity/profile/READ` ; un code inconnu renvoie `404 PROFILE_NOT_FOUND`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Détail du Profil",
        content = @Content(schema = @Schema(implementation = ProfileResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/profile/READ` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Code de Profil inconnu (`PROFILE_NOT_FOUND`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping("/{code}")
  public ProfileResponse get(
      @Parameter(description = "Code technique du Profil.") @PathVariable String code) {
    return ProfileResponse.from(getProfile.get(code));
  }
}
