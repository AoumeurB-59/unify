package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.ListMyLoginHistoryUseCase;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Objects;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Profil", description = "Profil de l'utilisateur authentifié.")
@RestController
@RequestMapping("/api/v1/me/login-history")
public class LoginHistoryController {

  private final ListMyLoginHistoryUseCase listMyLoginHistory;

  public LoginHistoryController(ListMyLoginHistoryUseCase listMyLoginHistory) {
    this.listMyLoginHistory = Objects.requireNonNull(listMyLoginHistory, "listMyLoginHistory");
  }

  @Operation(
      operationId = "listMyLoginHistory",
      summary = "Consulter l'historique de mes connexions",
      description =
          "Retourne les événements d'authentification de l'utilisateur authentifié, triés du plus"
              + " récent au plus ancien : connexions réussies et échouées, activation et"
              + " désactivation MFA, utilisation d'un code de secours et réinitialisation du mot de"
              + " passe. Le périmètre est déduit du jeton ; aucun autre utilisateur n'est"
              + " consultable.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Page de l'historique des connexions",
        content = @Content(schema = @Schema(implementation = LoginHistoryPageResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Paramètres invalides (`VALIDATION_ERROR`)",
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
  public LoginHistoryPageResponse list(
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
    return LoginHistoryPageResponse.from(listMyLoginHistory.list(page, size));
  }
}
