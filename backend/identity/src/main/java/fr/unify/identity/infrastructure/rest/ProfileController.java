package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.CreateProfileUseCase;
import fr.unify.identity.application.DeleteProfileUseCase;
import fr.unify.identity.application.GetProfileUseCase;
import fr.unify.identity.application.ListProfilesUseCase;
import fr.unify.identity.application.ProfileInput;
import fr.unify.identity.application.UpdateProfileUseCase;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AuthorizationPort;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Tag(name = "Profils", description = "Catalogue des Profils intégrés et personnalisés.")
@RestController
@RequestMapping("/api/v1/profiles")
public class ProfileController {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final ListProfilesUseCase listProfiles;
  private final GetProfileUseCase getProfile;
  private final CreateProfileUseCase createProfile;
  private final UpdateProfileUseCase updateProfile;
  private final DeleteProfileUseCase deleteProfile;
  private final AuthorizationPort authorization;

  public ProfileController(
      ListProfilesUseCase listProfiles,
      GetProfileUseCase getProfile,
      CreateProfileUseCase createProfile,
      UpdateProfileUseCase updateProfile,
      DeleteProfileUseCase deleteProfile,
      AuthorizationPort authorization) {
    this.listProfiles = Objects.requireNonNull(listProfiles, "listProfiles");
    this.getProfile = Objects.requireNonNull(getProfile, "getProfile");
    this.createProfile = Objects.requireNonNull(createProfile, "createProfile");
    this.updateProfile = Objects.requireNonNull(updateProfile, "updateProfile");
    this.deleteProfile = Objects.requireNonNull(deleteProfile, "deleteProfile");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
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

  @Operation(
      operationId = "createProfile",
      summary = "Créer un Profil personnalisé",
      description =
          "Crée un Profil personnalisé à partir des noms FR/AR/EN obligatoires, des descriptions"
              + " facultatives, d'une couleur de badge (`neutral` par défaut) et de `mfaRequired`"
              + " (`true` par défaut). Le code technique est généré à partir du nom français et"
              + " reste immuable ; le Profil naît sans aucune permission. Exige la permission"
              + " `identity/profile/CREATE`, vérifiée avant toute validation de corps.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Profil personnalisé créé",
        content = @Content(schema = @Schema(implementation = ProfileResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Champs invalides (`VALIDATION_ERROR`, `details[].code` parmi `REQUIRED`, `TOO_LONG`,"
                + " `INVALID_COLOR`, `NAME_ALREADY_EXISTS`) ou requête mal formée"
                + " (`INVALID_REQUEST`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/profile/CREATE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ProfileResponse create(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Métadonnées mutables du Profil personnalisé à créer.",
              required = true,
              content = @Content(schema = @Schema(implementation = ProfileRequest.class)))
          @RequestBody(required = false)
          String rawBody) {
    authorization.require(IdentityPermissions.PROFILE_CREATE);
    return ProfileResponse.from(createProfile.create(parseInput(rawBody)));
  }

  @Operation(
      operationId = "updateProfile",
      summary = "Modifier un Profil",
      description =
          "Modifie les champs mutables d'un Profil ; le code reste inchangé. Le Profil"
              + " Administrateur est immuable (`409 PROFILE_IMMUTABLE`) ; les quatre autres Profils"
              + " intégrés et les Profils personnalisés sont modifiables. Passer `mfaRequired` de"
              + " faux à vrai exige le TOTP Keycloak et révoque les sessions des Comptes actifs"
              + " nouvellement soumis au MFA. Exige la permission `identity/profile/UPDATE`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Profil mis à jour",
        content = @Content(schema = @Schema(implementation = ProfileResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Champs invalides (`VALIDATION_ERROR`) ou requête mal formée (`INVALID_REQUEST`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/profile/UPDATE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Code de Profil inconnu (`PROFILE_NOT_FOUND`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Profil Administrateur immuable (`PROFILE_IMMUTABLE`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PutMapping("/{code}")
  public ProfileResponse update(
      @Parameter(description = "Code technique du Profil.") @PathVariable String code,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Nouvelles métadonnées mutables du Profil.",
              required = true,
              content = @Content(schema = @Schema(implementation = ProfileRequest.class)))
          @RequestBody(required = false)
          String rawBody) {
    authorization.require(IdentityPermissions.PROFILE_UPDATE);
    return ProfileResponse.from(updateProfile.update(code, parseInput(rawBody)));
  }

  @Operation(
      operationId = "deleteProfile",
      summary = "Supprimer un Profil personnalisé",
      description =
          "Supprime un Profil personnalisé non porté par un Compte utilisateur ; ses permissions"
              + " sont retirées en cascade et l'historique de la matrice est conservé. Refuse tout"
              + " Profil intégré (`409 PROFILE_UNDELETABLE`) et tout Profil personnalisé encore"
              + " attribué (`409 PROFILE_ASSIGNED`). Exige la permission `identity/profile/DELETE`.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Profil supprimé"),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/profile/DELETE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Code de Profil inconnu (`PROFILE_NOT_FOUND`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description =
            "Profil intégré indestructible (`PROFILE_UNDELETABLE`) ou Profil personnalisé encore"
                + " porté (`PROFILE_ASSIGNED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @DeleteMapping("/{code}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(
      @Parameter(description = "Code technique du Profil.") @PathVariable String code) {
    deleteProfile.delete(code);
  }

  private static ProfileInput parseInput(String rawBody) {
    try {
      JsonNode root = rawBody == null || rawBody.isBlank() ? null : JSON.readTree(rawBody);
      if (root == null || !root.isObject()) {
        throw invalidBody();
      }
      return new ProfileInput(
          textField(root, "nameFr"),
          textField(root, "nameAr"),
          textField(root, "nameEn"),
          textField(root, "descriptionFr"),
          textField(root, "descriptionAr"),
          textField(root, "descriptionEn"),
          textField(root, "color"),
          booleanField(root, "mfaRequired"));
    } catch (HttpMessageNotReadableException exception) {
      throw exception;
    } catch (RuntimeException exception) {
      throw invalidBody();
    }
  }

  private static String textField(JsonNode root, String name) {
    JsonNode node = root.get(name);
    if (node == null || node.isNull()) {
      return null;
    }
    if (!node.isString()) {
      throw invalidBody();
    }
    return node.asString();
  }

  private static Boolean booleanField(JsonNode root, String name) {
    JsonNode node = root.get(name);
    if (node == null || node.isNull()) {
      return null;
    }
    if (!node.isBoolean()) {
      throw invalidBody();
    }
    return node.asBoolean();
  }

  private static HttpMessageNotReadableException invalidBody() {
    return new HttpMessageNotReadableException("Corps de requête de Profil illisible.", null);
  }
}
