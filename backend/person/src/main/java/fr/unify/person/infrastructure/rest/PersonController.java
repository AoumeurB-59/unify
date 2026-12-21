package fr.unify.person.infrastructure.rest;

import fr.unify.person.application.CreatePersonUseCase;
import fr.unify.person.application.GetPersonUseCase;
import fr.unify.person.application.ListPersonsUseCase;
import fr.unify.person.domain.Person;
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
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Personnes", description = "Création, consultation et recherche des Personnes.")
@RestController
@RequestMapping("/api/v1/persons")
public class PersonController {

  private final CreatePersonUseCase createPerson;
  private final GetPersonUseCase getPerson;
  private final ListPersonsUseCase listPersons;

  public PersonController(
      CreatePersonUseCase createPerson,
      GetPersonUseCase getPerson,
      ListPersonsUseCase listPersons) {
    this.createPerson = createPerson;
    this.getPerson = getPerson;
    this.listPersons = listPersons;
  }

  @Operation(
      operationId = "createPerson",
      summary = "Créer une Personne",
      description =
          "Crée une Personne (identité civile et coordonnées). L'e-mail est normalisé (espaces"
              + " retirés, minuscules) et doit être unique. Exige la permission"
              + " `person/person/CREATE` (détenue par le seul Profil Administrateur au lot 1).")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Personne créée",
        headers =
            @Header(
                name = "Location",
                description = "URI de la Personne créée.",
                schema = @Schema(type = "string")),
        content = @Content(schema = @Schema(implementation = PersonResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Champs invalides (`VALIDATION_ERROR`) ou requête mal formée (`INVALID_REQUEST`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `person/person/CREATE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description = "E-mail déjà utilisé par une autre Personne",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping
  public ResponseEntity<PersonResponse> create(@RequestBody CreatePersonRequest request) {
    Person person = createPerson.create(request.toCommand());
    return ResponseEntity.created(URI.create("/api/v1/persons/" + person.id()))
        .body(PersonResponse.from(person));
  }

  @Operation(
      operationId = "listPersons",
      summary = "Lister et rechercher les Personnes",
      description =
          "Retourne une page de Personnes triées par nom, prénom puis identifiant. Le paramètre"
              + " `search` filtre, sans distinction de casse, sur le nom, le prénom ou l'e-mail."
              + " Exige la permission `person/person/READ` (détenue par le seul Profil"
              + " Administrateur au lot 1).")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Page de Personnes",
        content = @Content(schema = @Schema(implementation = PersonPageResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Paramètres de pagination invalides",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `person/person/READ` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping
  public PersonPageResponse list(
      @Parameter(
              description = "Numéro de page, à partir de 0",
              schema = @Schema(type = "integer", minimum = "0"))
          @RequestParam(defaultValue = "0")
          int page,
      @Parameter(
              description = "Taille de page, de 1 à 100",
              schema = @Schema(type = "integer", minimum = "1", maximum = "100"))
          @RequestParam(defaultValue = "20")
          int size,
      @Parameter(
              description = "Filtre sur le nom, le prénom ou l'e-mail (insensible à la casse)",
              schema = @Schema(type = "string"))
          @RequestParam(required = false)
          String search) {
    return PersonPageResponse.from(listPersons.list(page, size, search));
  }

  @Operation(
      operationId = "getPerson",
      summary = "Consulter la fiche détaillée d'une Personne",
      description =
          "Exige la permission `person/person/READ` (détenue par le seul Profil Administrateur"
              + " au lot 1).")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Fiche de la Personne",
        content = @Content(schema = @Schema(implementation = PersonResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Identifiant mal formé (`INVALID_REQUEST`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `person/person/READ` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Personne introuvable",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping("/{id}")
  public PersonResponse get(
      @Parameter(description = "Identifiant UUID de la Personne.") @PathVariable UUID id) {
    return PersonResponse.from(getPerson.get(id));
  }
}
