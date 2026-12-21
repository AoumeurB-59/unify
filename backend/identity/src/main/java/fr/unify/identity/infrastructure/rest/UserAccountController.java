package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.GetUserAccountUseCase;
import fr.unify.identity.application.InviteUserAccountUseCase;
import fr.unify.identity.application.ResendInvitationUseCase;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Comptes utilisateur",
    description = "Invitation, consultation et renvoi d'invitation des Comptes utilisateur.")
@RestController
@RequestMapping("/api/v1/persons/{personId}/account")
public class UserAccountController {

  private final InviteUserAccountUseCase inviteAccount;
  private final ResendInvitationUseCase resendInvitation;
  private final GetUserAccountUseCase getAccount;

  public UserAccountController(
      InviteUserAccountUseCase inviteAccount,
      ResendInvitationUseCase resendInvitation,
      GetUserAccountUseCase getAccount) {
    this.inviteAccount = Objects.requireNonNull(inviteAccount, "inviteAccount");
    this.resendInvitation = Objects.requireNonNull(resendInvitation, "resendInvitation");
    this.getAccount = Objects.requireNonNull(getAccount, "getAccount");
  }

  @Operation(
      operationId = "inviteUserAccount",
      summary = "Inviter un Compte utilisateur depuis une Personne",
      description =
          "Crée l'utilisateur dans Keycloak via l'API Admin, impose le MFA TOTP aux Profils à"
              + " privilèges (Administrateur, Personnel administratif), déclenche l'e-mail"
              + " d'action à usage unique et à durée limitée, puis enregistre le Compte"
              + " utilisateur lié par `sub` avec le Profil self-service Élève / Adhérent et trace"
              + " l'invitation dans le journal d'audit. Exige la permission"
              + " `identity/account/CREATE`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Compte utilisateur invité",
        headers =
            @Header(
                name = "Location",
                description = "URI du Compte utilisateur créé.",
                schema = @Schema(type = "string")),
        content = @Content(schema = @Schema(implementation = UserAccountResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Profils invalides (`VALIDATION_ERROR`, `details[].code=REQUIRED` ou"
                + " `INVALID_PROFILE`) ou requête mal formée (`INVALID_REQUEST`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/account/CREATE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Personne introuvable (`PERSON_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description =
            "Un Compte utilisateur existe déjà pour cette Personne"
                + " (`ACCOUNT_ALREADY_EXISTS_FOR_PERSON`) ou conflit de sujet Keycloak"
                + " (`ACCOUNT_CONFLICT`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description =
            "API Admin Keycloak indisponible ; aucun compte n'a été enregistré"
                + " (`IDENTITY_PROVIDER_UNAVAILABLE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping
  public ResponseEntity<UserAccountResponse> invite(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID personId,
      @RequestBody InviteUserAccountRequest request) {
    UserAccount account = inviteAccount.invite(personId, request.profiles());
    return ResponseEntity.created(URI.create("/api/v1/persons/" + personId + "/account"))
        .body(UserAccountResponse.from(account));
  }

  @Operation(
      operationId = "getUserAccount",
      summary = "Consulter le Compte utilisateur d'une Personne",
      description =
          "Retourne l'état du Compte utilisateur rattaché à la Personne, dont l'état de"
              + " l'invitation (en attente ou acceptée) et ses Profils. Exige la permission"
              + " `identity/account/READ`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Compte utilisateur de la Personne",
        content = @Content(schema = @Schema(implementation = UserAccountResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/account/READ` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Aucun Compte utilisateur pour cette Personne (`ACCOUNT_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping
  public UserAccountResponse get(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID personId) {
    return UserAccountResponse.from(getAccount.getForPerson(personId));
  }

  @Operation(
      operationId = "resendInvitation",
      summary = "Renvoyer l'invitation d'un Compte utilisateur",
      description =
          "Redéclenche l'e-mail d'action à usage unique et à durée limitée tant que l'invitation"
              + " n'est pas acceptée ; une invitation déjà acceptée est refusée. Exige la"
              + " permission `identity/account/UPDATE`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Invitation renvoyée ; Compte utilisateur inchangé",
        content = @Content(schema = @Schema(implementation = UserAccountResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/account/UPDATE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Aucun Compte utilisateur pour cette Personne (`ACCOUNT_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description = "L'invitation est déjà acceptée (`INVITATION_ALREADY_ACCEPTED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description = "API Admin Keycloak indisponible (`IDENTITY_PROVIDER_UNAVAILABLE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping("/invitation/resend")
  public UserAccountResponse resend(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID personId) {
    return UserAccountResponse.from(resendInvitation.resend(personId));
  }
}
