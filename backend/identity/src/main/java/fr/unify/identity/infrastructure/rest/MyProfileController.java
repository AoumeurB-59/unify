package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.CancelEmailChangeUseCase;
import fr.unify.identity.application.GetMyProfileUseCase;
import fr.unify.identity.application.RequestEmailChangeUseCase;
import fr.unify.identity.application.UpdateMyPersonUseCase;
import fr.unify.shared.infrastructure.rest.ApiError;
import fr.unify.shared.infrastructure.rest.PendingEmailChangeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
  private final RequestEmailChangeUseCase requestEmailChange;
  private final CancelEmailChangeUseCase cancelEmailChange;

  public MyProfileController(
      GetMyProfileUseCase getMyProfile,
      UpdateMyPersonUseCase updateMyPerson,
      RequestEmailChangeUseCase requestEmailChange,
      CancelEmailChangeUseCase cancelEmailChange) {
    this.getMyProfile = Objects.requireNonNull(getMyProfile, "getMyProfile");
    this.updateMyPerson = Objects.requireNonNull(updateMyPerson, "updateMyPerson");
    this.requestEmailChange = Objects.requireNonNull(requestEmailChange, "requestEmailChange");
    this.cancelEmailChange = Objects.requireNonNull(cancelEmailChange, "cancelEmailChange");
  }

  @Operation(
      operationId = "getMyProfile",
      summary = "Consulter mon profil",
      description =
          "Retourne l'identité, l'e-mail, le téléphone facultatif, l'éventuelle demande de"
              + " changement d'e-mail en attente (`pendingEmail`, `pendingEmailExpiresAt`,"
              + " nullables) et les Profils cumulés de l'utilisateur authentifié. Endpoint"
              + " self-service : un jeton valide et un Compte utilisateur actif suffisent.")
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
              + " vide efface la coordonnée), composé de 8 à 15 chiffres avec indicatif `+`"
              + " optionnel en tête et séparateurs espace, point, tiret ou parenthèses. Une"
              + " Personne anonymisée ne peut plus être modifiée. Une modification sans changement"
              + " réel renvoie `200` sans écriture ni entrée d'audit ; toute modification effective"
              + " est tracée dans le journal d'audit (`PERSON_UPDATED`) avec les seuls noms des"
              + " champs modifiés. Endpoint self-service : un jeton valide et un Compte utilisateur"
              + " actif suffisent.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Profil actualisé de l'utilisateur authentifié",
        content = @Content(schema = @Schema(implementation = MyProfileResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Champs invalides (`VALIDATION_ERROR`, avec `details[].code` parmi `REQUIRED`,"
                + " `TOO_LONG`, `INVALID_PHONE`, `INVALID_BIRTH_DATE`) ou requête mal formée"
                + " (`INVALID_REQUEST`).",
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

  @Operation(
      operationId = "requestEmailChange",
      summary = "Demander le changement de mon adresse e-mail",
      description =
          "Enregistre une demande de changement d'e-mail à vérifier depuis la nouvelle adresse."
              + " L'adresse est normalisée (espaces de début et de fin retirés, minuscules) et"
              + " validée comme à la création (`REQUIRED`, `TOO_LONG`, `INVALID_EMAIL`) ; la"
              + " langue des e-mails techniques est `fr` par défaut, `ar` ou `en`"
              + " (`INVALID_LANGUAGE`"
              + " sinon). Une adresse égale à l'adresse actuelle est un no-op (`204`) sans"
              + " écriture ni audit. Une adresse différente valide remplace une éventuelle demande"
              + " en attente, publie les jobs de vérification et de notification dans l'outbox et"
              + " renvoie `202` avec l'adresse cible et son échéance (24 h) ; `PERSON_EMAIL_CHANGE_"
              + "REQUESTED` n'est écrit que lors de la création ou d'un changement d'adresse cible."
              + " Refuse une adresse déjà utilisée par une autre Personne, un utilisateur Keycloak"
              + " non rattaché au compte ou une autre demande en attente (`409"
              + " PERSON_EMAIL_ALREADY_EXISTS`) et une Personne anonymisée (`409"
              + " PERSON_ANONYMIZED`). Endpoint self-service : un jeton valide et un Compte"
              + " utilisateur actif suffisent, aucune permission matricielle n'est exigée.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "202",
        description = "Demande enregistrée et mise en file pour envoi de la vérification",
        content = @Content(schema = @Schema(implementation = PendingEmailChangeResponse.class))),
    @ApiResponse(
        responseCode = "204",
        description = "Adresse identique à l'adresse actuelle : aucune demande ni écriture"),
    @ApiResponse(
        responseCode = "400",
        description =
            "Champs invalides (`VALIDATION_ERROR`, avec `details[].code` parmi `REQUIRED`,"
                + " `TOO_LONG`, `INVALID_EMAIL`, `INVALID_LANGUAGE`) ou requête mal formée"
                + " (`INVALID_REQUEST`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Compte utilisateur désactivé (`ACCESS_DENIED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Aucun Compte utilisateur pour le sujet authentifié (`ACCOUNT_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description =
            "Adresse déjà utilisée (`PERSON_EMAIL_ALREADY_EXISTS`) ou Personne anonymisée"
                + " (`PERSON_ANONYMIZED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description =
            "Fournisseur d'identité indisponible lors du contrôle d'unicité"
                + " (`IDENTITY_PROVIDER_UNAVAILABLE`) ; aucune demande n'est enregistrée.",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PutMapping("/email")
  public ResponseEntity<PendingEmailChangeResponse> requestEmail(
      @RequestBody UpdateMyEmailRequest request) {
    return requestEmailChange
        .request(request.toCommand())
        .map(pending ->
            ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(
                    new PendingEmailChangeResponse(
                        pending.pendingEmail(), pending.pendingEmailExpiresAt())))
        .orElseGet(() -> ResponseEntity.noContent().build());
  }

  @Operation(
      operationId = "cancelEmailChange",
      summary = "Annuler ma demande de changement d'e-mail",
      description =
          "Annule la demande de changement d'e-mail en attente du Compte utilisateur actif du"
              + " sujet authentifié (`204` idempotent). L'annulation effective d'une demande"
              + " existante invalide son jeton et écrit `PERSON_EMAIL_CHANGE_CANCELLED` dans la"
              + " même transaction ; aucune écriture d'audit si aucune demande n'était en attente."
              + " Endpoint self-service : un jeton valide et un Compte utilisateur actif"
              + " suffisent.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "204",
        description = "Demande annulée ou aucune demande en attente"),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Compte utilisateur désactivé (`ACCESS_DENIED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Aucun Compte utilisateur pour le sujet authentifié (`ACCOUNT_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @DeleteMapping("/email")
  public ResponseEntity<Void> cancelEmail() {
    cancelEmailChange.cancel();
    return ResponseEntity.noContent().build();
  }
}
