package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.AssignProfileUseCase;
import fr.unify.identity.application.DeactivateAccountUseCase;
import fr.unify.identity.application.DeleteUserAccountUseCase;
import fr.unify.identity.application.GetUserAccountUseCase;
import fr.unify.identity.application.InviteUserAccountUseCase;
import fr.unify.identity.application.ReactivateAccountUseCase;
import fr.unify.identity.application.RemoveProfileUseCase;
import fr.unify.identity.application.ResendInvitationUseCase;
import fr.unify.identity.application.RevokeAccountSessionsUseCase;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Comptes utilisateur",
    description =
        "Invitation, consultation, gestion des Profils, cycle de vie et suppression RGPD des"
            + " Comptes utilisateur.")
@RestController
@RequestMapping("/api/v1/persons/{personId}/account")
public class UserAccountController {

  private final InviteUserAccountUseCase inviteAccount;
  private final ResendInvitationUseCase resendInvitation;
  private final GetUserAccountUseCase getAccount;
  private final AssignProfileUseCase assignProfile;
  private final RemoveProfileUseCase removeProfile;
  private final DeactivateAccountUseCase deactivateAccount;
  private final ReactivateAccountUseCase reactivateAccount;
  private final RevokeAccountSessionsUseCase revokeAccountSessions;
  private final DeleteUserAccountUseCase deleteAccount;

  public UserAccountController(
      InviteUserAccountUseCase inviteAccount,
      ResendInvitationUseCase resendInvitation,
      GetUserAccountUseCase getAccount,
      AssignProfileUseCase assignProfile,
      RemoveProfileUseCase removeProfile,
      DeactivateAccountUseCase deactivateAccount,
      ReactivateAccountUseCase reactivateAccount,
      RevokeAccountSessionsUseCase revokeAccountSessions,
      DeleteUserAccountUseCase deleteAccount) {
    this.inviteAccount = Objects.requireNonNull(inviteAccount, "inviteAccount");
    this.resendInvitation = Objects.requireNonNull(resendInvitation, "resendInvitation");
    this.getAccount = Objects.requireNonNull(getAccount, "getAccount");
    this.assignProfile = Objects.requireNonNull(assignProfile, "assignProfile");
    this.removeProfile = Objects.requireNonNull(removeProfile, "removeProfile");
    this.deactivateAccount = Objects.requireNonNull(deactivateAccount, "deactivateAccount");
    this.reactivateAccount = Objects.requireNonNull(reactivateAccount, "reactivateAccount");
    this.revokeAccountSessions =
        Objects.requireNonNull(revokeAccountSessions, "revokeAccountSessions");
    this.deleteAccount = Objects.requireNonNull(deleteAccount, "deleteAccount");
  }

  @Operation(
      operationId = "inviteUserAccount",
      summary = "Inviter un Compte utilisateur depuis une Personne",
      description =
          "Crée l'utilisateur dans Keycloak via l'API Admin, impose le MFA TOTP selon les"
              + " métadonnées des Profils demandés, déclenche l'e-mail d'action à usage unique et à"
              + " durée limitée, puis enregistre le Compte utilisateur lié par `sub` avec le Profil"
              + " self-service Élève / Adhérent et trace l'invitation dans le journal d'audit."
              + " Exige la permission `identity/account/CREATE` ; un code de Profil inconnu renvoie"
              + " `404 PROFILE_NOT_FOUND`.")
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
        description =
            "Personne introuvable (`PERSON_NOT_FOUND`) ou code de Profil inconnu"
                + " (`PROFILE_NOT_FOUND`)",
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

  @Operation(
      operationId = "assignProfile",
      summary = "Attribuer un Profil supplémentaire à un Compte utilisateur",
      description =
          "Attribue un Profil supplémentaire au Compte utilisateur ; le Profil self-service"
              + " Élève / Adhérent est toujours détenu. Si l'attribution rend le Compte utilisateur"
              + " porteur d'un Profil à privilèges (Administrateur, Personnel administratif), le"
              + " MFA TOTP obligatoire est exigé dans Keycloak et les sessions actives sont"
              + " révoquées afin que le MFA s'applique dès la connexion suivante. Les droits"
              + " effectifs du Compte utilisateur suivent immédiatement et le changement est tracé"
              + " dans le journal d'audit (`ACCOUNT_PROFILES_CHANGED`). Exige la permission"
              + " `identity/account/UPDATE`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Profil attribué ; Compte utilisateur mis à jour",
        content = @Content(schema = @Schema(implementation = UserAccountResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Profil absent (`VALIDATION_ERROR`, `details[].code=REQUIRED`) ou requête mal formée"
                + " (`INVALID_REQUEST`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description =
            "Compte introuvable (`ACCOUNT_NOT_FOUND`) ou code de Profil inconnu"
                + " (`PROFILE_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/account/UPDATE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Profil déjà attribué au Compte utilisateur (`PROFILE_ALREADY_ASSIGNED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description =
            "API Admin Keycloak indisponible lors de l'exigence du MFA TOTP"
                + " (`IDENTITY_PROVIDER_UNAVAILABLE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping("/profiles")
  public UserAccountResponse assignProfile(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID personId,
      @RequestBody AssignProfileRequest request) {
    return UserAccountResponse.from(assignProfile.assign(personId, request.profile()));
  }

  @Operation(
      operationId = "removeProfile",
      summary = "Retirer un Profil à un Compte utilisateur",
      description =
          "Retire un Profil au Compte utilisateur. Le Profil self-service Élève / Adhérent ne"
              + " peut jamais être retiré (`409 SELF_SERVICE_PROFILE_REQUIRED`). Les droits"
              + " effectifs du Compte utilisateur suivent immédiatement et le changement est tracé"
              + " dans le journal d'audit (`ACCOUNT_PROFILES_CHANGED`). Exige la permission"
              + " `identity/account/UPDATE`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Profil retiré ; Compte utilisateur mis à jour",
        content = @Content(schema = @Schema(implementation = UserAccountResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description =
            "Compte introuvable (`ACCOUNT_NOT_FOUND`) ou code de Profil inconnu"
                + " (`PROFILE_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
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
        description =
            "Profil self-service non retirable (`SELF_SERVICE_PROFILE_REQUIRED`) ou Profil non"
                + " attribué au Compte utilisateur (`PROFILE_NOT_ASSIGNED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @DeleteMapping("/profiles/{profile}")
  public UserAccountResponse removeProfile(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID personId,
      @Parameter(description = "Code technique du Profil à retirer.") @PathVariable
          String profile) {
    return UserAccountResponse.from(removeProfile.remove(personId, profile));
  }

  @Operation(
      operationId = "deactivateUserAccount",
      summary = "Désactiver un Compte utilisateur",
      description =
          "Désactive l'utilisateur dans Keycloak (connexion refusée et sessions actives"
              + " révoquées) puis le Compte utilisateur dans l'application : un jeton encore"
              + " valide est refusé (`403 ACCESS_DENIED`). La désactivation est tracée dans le"
              + " journal d'audit (`ACCOUNT_DISABLED`). Exige la permission"
              + " `identity/account/UPDATE`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Compte utilisateur désactivé",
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
        description = "Le Compte utilisateur est déjà désactivé (`ACCOUNT_ALREADY_DISABLED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description =
            "API Admin Keycloak indisponible ; le Compte utilisateur reste actif"
                + " (`IDENTITY_PROVIDER_UNAVAILABLE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping("/deactivate")
  public UserAccountResponse deactivate(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID personId) {
    return UserAccountResponse.from(deactivateAccount.deactivate(personId));
  }

  @Operation(
      operationId = "reactivateUserAccount",
      summary = "Réactiver un Compte utilisateur désactivé",
      description =
          "Réactive l'utilisateur dans Keycloak puis le Compte utilisateur dans l'application ;"
              + " l'accès est rétabli. La réactivation est tracée dans le journal d'audit"
              + " (`ACCOUNT_REACTIVATED`). Exige la permission `identity/account/UPDATE`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Compte utilisateur réactivé",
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
        description = "Le Compte utilisateur est déjà actif (`ACCOUNT_ALREADY_ACTIVE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description =
            "API Admin Keycloak indisponible ; le Compte utilisateur reste désactivé"
                + " (`IDENTITY_PROVIDER_UNAVAILABLE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping("/reactivate")
  public UserAccountResponse reactivate(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID personId) {
    return UserAccountResponse.from(reactivateAccount.reactivate(personId));
  }

  @Operation(
      operationId = "revokeUserAccountSessions",
      summary = "Révoquer les sessions actives d'un Compte utilisateur",
      description =
          "Révoque immédiatement toutes les sessions actives du Compte utilisateur via l'API"
              + " Admin Keycloak (déconnexion à distance) et trace l'action dans le journal"
              + " d'audit (`ACCOUNT_SESSIONS_REVOKED`). Exige la permission"
              + " `identity/account/UPDATE`.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Sessions révoquées"),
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
        responseCode = "503",
        description = "API Admin Keycloak indisponible (`IDENTITY_PROVIDER_UNAVAILABLE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping("/sessions/revoke")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void revokeSessions(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID personId) {
    revokeAccountSessions.revokeSessions(personId);
  }

  @Operation(
      operationId = "deleteUserAccount",
      summary = "Supprimer définitivement le Compte utilisateur d'une Personne",
      description =
          "Supprime définitivement l'utilisateur dans Keycloak via l'API Admin puis le Compte"
              + " utilisateur et ses Profils dans l'application : l'accès est définitivement"
              + " supprimé. La suppression est tracée dans le journal d'audit append-only"
              + " (`ACCOUNT_DELETED`), qui conserve la référence pseudonymisée de la Personne."
              + " Exige la permission `identity/account/DELETE`.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Compte utilisateur définitivement supprimé"),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/account/DELETE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Aucun Compte utilisateur pour cette Personne (`ACCOUNT_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description =
            "API Admin Keycloak indisponible ; le Compte utilisateur n'a pas été supprimé"
                + " (`IDENTITY_PROVIDER_UNAVAILABLE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @DeleteMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID personId) {
    deleteAccount.delete(personId);
  }
}
