package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.GetMyProfileUseCase;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Objects;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Profil", description = "Profil de l'utilisateur authentifié.")
@RestController
@RequestMapping("/api/v1/me")
public class MyProfileController {

  private final GetMyProfileUseCase getMyProfile;

  public MyProfileController(GetMyProfileUseCase getMyProfile) {
    this.getMyProfile = Objects.requireNonNull(getMyProfile, "getMyProfile");
  }

  @Operation(
      operationId = "getMyProfile",
      summary = "Consulter mon profil",
      description =
          "Retourne l'identité, l'e-mail et les Profils cumulés de l'utilisateur authentifié."
              + " Endpoint self-service : un jeton valide et un Compte utilisateur actif suffisent.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Profil de l'utilisateur authentifié",
        content = @Content(schema = @Schema(implementation = MyProfileResponse.class))),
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
}
