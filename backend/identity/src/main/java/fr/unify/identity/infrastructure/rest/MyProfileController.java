package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.GetMyProfileUseCase;
import fr.unify.identity.application.UpdateMyPersonUseCase;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Objects;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Profil", description = "Profil de l'utilisateur authentifié.")
@RestController
@RequestMapping("/api/v1/me")
public class MyProfileController {

  private final GetMyProfileUseCase getMyProfile;
  private final UpdateMyPersonUseCase updateMyPerson;

  public MyProfileController(
      GetMyProfileUseCase getMyProfile, UpdateMyPersonUseCase updateMyPerson) {
    this.getMyProfile = Objects.requireNonNull(getMyProfile, "getMyProfile");
    this.updateMyPerson = Objects.requireNonNull(updateMyPerson, "updateMyPerson");
  }

  @Operation(
      operationId = "getMyProfile",
      summary = "Consulter mon profil",
      description =
          "Retourne l'identité, l'e-mail, le téléphone facultatif et les Profils cumulés de"
              + " l'utilisateur authentifié. Endpoint self-service : un jeton valide et un Compte"
              + " utilisateur actif suffisent.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Profil de l'utilisateur authentifié",
        content = @Content(schema = @Schema(implementation = MyProfileResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Compte désactivé (`ACCESS_DENIED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Aucun Compte utilisateur pour le sujet authentifié (`ACCOUNT_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping
  public MyProfileResponse get() {
    return MyProfileResponse.from(getMyProfile.get());
  }

  @Operation(
      operationId = "updateMyPerson",
      summary = "Modifier les informations de mon profil",
      description =
          "Modifie les seuls `lastName`, `firstName`, `birthDate` et `phone` de la Personne liée au"
              + " Compte utilisateur actif du sujet du jeton ; l'e-mail n'est jamais modifié, même"
              + " s'il est présent dans le corps, et aucun identifiant de Personne n'est accepté."
              + " La date de naissance est obligatoire, au format ISO `yyyy-MM-dd`, au plus la date"
              + " du jour, sans borne d'ancienneté ; le téléphone est facultatif (absent, `null` ou"
              + " vide efface la coordonnée). Une Personne anonymisée ne peut plus être modifiée."
              + " Une modification sans changement réel renvoie `200` sans écriture ni entrée"
              + " d'audit ; toute modification effective est tracée dans le journal d'audit"
              + " (`PERSON_UPDATED`) avec les seuls noms des champs modifiés. Endpoint"
              + " self-service : un jeton valide et un Compte utilisateur actif suffisent.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Profil actualisé de l'utilisateur authentifié",
        content = @Content(schema = @Schema(implementation = MyProfileResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Champs invalides (`VALIDATION_ERROR`, avec `details[].code` parmi `REQUIRED`,"
                + " `TOO_LONG`, `INVALID_BIRTH_DATE`) ou requête mal formée (`INVALID_REQUEST`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Compte désactivé (`ACCESS_DENIED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Aucun Compte utilisateur pour le sujet authentifié (`ACCOUNT_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description = "La Personne liée au Compte utilisateur est anonymisée (`PERSON_ANONYMIZED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PutMapping("/person")
  public MyProfileResponse update(@RequestBody UpdateMyPersonRequest request) {
    return MyProfileResponse.from(updateMyPerson.update(request.toCommand()));
  }
}
