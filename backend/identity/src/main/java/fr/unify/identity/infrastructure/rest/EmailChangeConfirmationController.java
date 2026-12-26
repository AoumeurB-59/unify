package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.ConfirmEmailChangeUseCase;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Changement d'e-mail",
    description = "Confirmation publique d'un changement d'e-mail vérifié.")
@RestController
@RequestMapping("/api/v1/email-changes")
public class EmailChangeConfirmationController {

  private final ConfirmEmailChangeUseCase confirmEmailChange;

  public EmailChangeConfirmationController(ConfirmEmailChangeUseCase confirmEmailChange) {
    this.confirmEmailChange = Objects.requireNonNull(confirmEmailChange, "confirmEmailChange");
  }

  @Operation(
      operationId = "confirmEmailChange",
      summary = "Confirmer un changement d'e-mail depuis un lien public",
      description =
          "Endpoint public, sans authentification : le titulaire du lien fournit le jeton reçu par"
              + " e-mail. Consomme atomiquement la demande correspondant à l'empreinte SHA-256 du"
              + " jeton (un seul clic concurrent réussit), vérifie que la Personne n'est pas"
              + " anonymisée et que l'adresse est toujours disponible, puis synchronise Keycloak"
              + " (`email`, `username`, `emailVerified=true`), renvoie l'e-mail d'activation si"
              + " l'invitation du Compte utilisateur est encore en attente et révoque toutes les"
              + " sessions avant toute écriture en base. En cas de succès, `Personne.email` est mis"
              + " à jour, la demande est supprimée et `PERSON_UPDATED` (`fields=email`, acteur ="
              + " demandeur d'origine, aucune valeur d'adresse) est écrit dans la même transaction."
              + " Un jeton inconnu, expiré ou déjà consommé renvoie le même code générique"
              + " (`INVALID_EMAIL_CHANGE_TOKEN`) sans écriture ni audit ; une indisponibilité"
              + " Keycloak renvoie `IDENTITY_PROVIDER_UNAVAILABLE` sans modification en base et"
              + " laisse le jeton utilisable.")
  @SecurityRequirements
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Confirmation effectuée ; adresse basculée"),
    @ApiResponse(
        responseCode = "400",
        description =
            "Jeton inconnu, expiré ou déjà utilisé (`INVALID_EMAIL_CHANGE_TOKEN`), champs invalides"
                + " (`VALIDATION_ERROR`, avec `details[].code` `REQUIRED` ou `TOO_LONG` pour"
                + " `token`) ou corps mal formé (`INVALID_REQUEST`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description =
            "Adresse devenue indisponible (`PERSON_EMAIL_ALREADY_EXISTS`) ou Personne anonymisée"
                + " (`PERSON_ANONYMIZED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description =
            "Fournisseur d'identité indisponible (`IDENTITY_PROVIDER_UNAVAILABLE`) ; aucune"
                + " modification en base et jeton encore utilisable.",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping("/confirm")
  public ResponseEntity<Void> confirm(@RequestBody ConfirmEmailChangeRequest request) {
    confirmEmailChange.confirm(request == null ? null : request.token());
    return ResponseEntity.noContent().build();
  }
}
