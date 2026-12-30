package fr.unify.person.infrastructure.rest;

import fr.unify.person.application.AnonymizePersonUseCase;
import fr.unify.person.application.CancelPersonEmailChangeUseCase;
import fr.unify.person.application.CreatePersonUseCase;
import fr.unify.person.application.GetPersonUseCase;
import fr.unify.person.application.ListPersonsUseCase;
import fr.unify.person.application.PendingEmailChangeView;
import fr.unify.person.application.PersonEmailChangeResult;
import fr.unify.person.application.PersonPendingEmailPort;
import fr.unify.person.application.RequestPersonEmailChange;
import fr.unify.person.application.RequestPersonEmailChangeUseCase;
import fr.unify.person.application.UpdatePersonUseCase;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonUpdate;
import fr.unify.shared.infrastructure.rest.ApiError;
import fr.unify.shared.infrastructure.rest.PendingEmailChangeResponse;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Personnes",
    description =
        "Création, consultation, recherche, modification et anonymisation RGPD des Personnes.")
@RestController
@RequestMapping("/api/v1/persons")
public class PersonController {

  private final CreatePersonUseCase createPerson;
  private final GetPersonUseCase getPerson;
  private final ListPersonsUseCase listPersons;
  private final UpdatePersonUseCase updatePerson;
  private final AnonymizePersonUseCase anonymizePerson;
  private final RequestPersonEmailChangeUseCase requestPersonEmailChange;
  private final CancelPersonEmailChangeUseCase cancelPersonEmailChange;
  private final PersonPendingEmailPort pendingEmailChanges;

  public PersonController(
      CreatePersonUseCase createPerson,
      GetPersonUseCase getPerson,
      ListPersonsUseCase listPersons,
      UpdatePersonUseCase updatePerson,
      AnonymizePersonUseCase anonymizePerson,
      RequestPersonEmailChangeUseCase requestPersonEmailChange,
      CancelPersonEmailChangeUseCase cancelPersonEmailChange,
      PersonPendingEmailPort pendingEmailChanges) {
    this.createPerson = createPerson;
    this.getPerson = getPerson;
    this.listPersons = listPersons;
    this.updatePerson = updatePerson;
    this.anonymizePerson = anonymizePerson;
    this.requestPersonEmailChange = requestPersonEmailChange;
    this.cancelPersonEmailChange = cancelPersonEmailChange;
    this.pendingEmailChanges = pendingEmailChanges;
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
        .body(response(person));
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
    return response(getPerson.get(id));
  }

  @Operation(
      operationId = "updatePerson",
      summary = "Modifier les informations d'une Personne",
      description =
          "Modifie les seuls `lastName`, `firstName`, `birthDate` et `phone` de la Personne visée ;"
              + " l'e-mail, l'identifiant, l'éventuel Compte utilisateur et ses Profils ne sont"
              + " jamais modifiés, même s'ils sont présents dans le corps. La date de naissance est"
              + " obligatoire, au format ISO `yyyy-MM-dd`, au plus la date du jour, sans borne"
              + " d'ancienneté ; le téléphone est facultatif (absent, `null` ou vide efface la"
              + " coordonnée), composé de 8 à 15 chiffres avec indicatif `+` optionnel en tête et"
              + " séparateurs espace, point, tiret ou parenthèses. Une Personne anonymisée ne peut"
              + " plus être modifiée (`409 PERSON_ANONYMIZED`). Une modification sans changement"
              + " réel renvoie `200` sans écriture ni entrée d'audit ; toute modification effective"
              + " est tracée dans le journal d'audit (`PERSON_UPDATED`) avec les seuls noms des"
              + " champs modifiés. Exige la permission `person/person/UPDATE` (détenue par le seul"
              + " Profil Administrateur par défaut).")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Personne actualisée",
        content = @Content(schema = @Schema(implementation = PersonResponse.class))),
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
        description =
            "Permission `person/person/UPDATE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Personne introuvable (`PERSON_NOT_FOUND`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description = "La Personne est anonymisée (`PERSON_ANONYMIZED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PutMapping("/{id}")
  public PersonResponse update(
      @Parameter(description = "Identifiant UUID de la Personne à modifier.") @PathVariable UUID id,
      @RequestBody UpdatePersonRequest request) {
    PersonUpdate result = updatePerson.update(id, request.toCommand());
    return response(result.person());
  }

  @Operation(
      operationId = "anonymizePerson",
      summary = "Anonymiser irréversiblement les données personnelles d'une Personne",
      description =
          "Remplace de façon irréversible l'identité civile et les coordonnées d'une Personne"
              + " (nom, prénom, date de naissance, e-mail, téléphone) par des valeurs neutres non"
              + " réidentifiables, sur demande RGPD ; l'identité d'un éventuel Compte utilisateur"
              + " rattaché est aussi anonymisée dans Keycloak. L'identifiant de la Personne est"
              + " conservé afin que le journal d'audit (identifiant pseudonymisé) reste lisible."
              + " L'action est tracée dans le journal d'audit (`PERSON_ANONYMIZED`). Exige la"
              + " permission `person/person/DELETE` (détenue par le seul Profil Administrateur au"
              + " lot 1).")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Personne anonymisée ; aucune donnée d'origine n'est conservée",
        content = @Content(schema = @Schema(implementation = PersonResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Identifiant mal formé (`INVALID_REQUEST`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `person/person/DELETE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Personne introuvable (`PERSON_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description =
            "API Admin Keycloak indisponible lors de l'anonymisation de l'éventuel Compte"
                + " utilisateur rattaché ; la Personne n'a pas été anonymisée"
                + " (`IDENTITY_PROVIDER_UNAVAILABLE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping("/{id}/anonymize")
  public PersonResponse anonymize(
      @Parameter(description = "Identifiant UUID de la Personne à anonymiser.") @PathVariable
          UUID id) {
    return response(anonymizePerson.anonymize(id));
  }

  @Operation(
      operationId = "requestPersonEmailChange",
      summary = "Demander le changement de l'e-mail d'une Personne",
      description =
          "Permet à un détenteur de `person/person/UPDATE` de changer l'e-mail d'une Personne. Le"
              + " corps `{email, language?}` (`fr` par défaut, `ar` ou `en`) est validé et"
              + " normalisé comme pour le self-service"
              + " (`REQUIRED`, `TOO_LONG`, `INVALID_EMAIL`, `INVALID_LANGUAGE`). Pour une Personne"
              + " dotée d'un Compte utilisateur (actif, désactivé ou invitation en attente), la"
              + " demande suit le flux différé vérifié avec le canal `ADMINISTRATION` : `202` avec"
              + " `pendingEmail` et `pendingEmailExpiresAt` (24 h) après publication des jobs"
              + " outbox ; `PERSON_EMAIL_CHANGE_REQUESTED` n'est écrit que lors de la création ou"
              + " d'un changement d'adresse cible ; une adresse égale à l'adresse actuelle est un"
              + " no-op `204` ; une nouvelle demande remplace la précédente. Pour une Personne"
              + " sans Compte utilisateur, l'e-mail est mis à jour directement (`200` avec la fiche"
              + " actualisée, ou `200` sans changement si identique), sans demande en attente,"
              + " jeton ni job, avec `PERSON_UPDATED` (`fields=email`) dans la même transaction."
              + " Refuse une adresse déjà utilisée ou ciblée (`409 PERSON_EMAIL_ALREADY_EXISTS`),"
              + " une Personne anonymisée (`409 PERSON_ANONYMIZED`) et une indisponibilité de"
              + " Keycloak (`503 IDENTITY_PROVIDER_UNAVAILABLE`).")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description =
            "Personne sans Compte utilisateur : e-mail mis à jour directement (ou inchangé)",
        content = @Content(schema = @Schema(implementation = PersonResponse.class))),
    @ApiResponse(
        responseCode = "202",
        description =
            "Personne avec Compte utilisateur : demande en attente enregistrée et mise en file",
        content = @Content(schema = @Schema(implementation = PendingEmailChangeResponse.class))),
    @ApiResponse(
        responseCode = "204",
        description =
            "Personne avec Compte utilisateur : adresse identique à l'adresse actuelle, aucune"
                + " demande ni écriture"),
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
        description =
            "Permission `person/person/UPDATE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Personne introuvable (`PERSON_NOT_FOUND`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description =
            "Adresse déjà utilisée (`PERSON_EMAIL_ALREADY_EXISTS`) ou Personne anonymisée"
                + " (`PERSON_ANONYMIZED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "503",
        description =
            "Fournisseur d'identité indisponible lors du contrôle d'unicité"
                + " (`IDENTITY_PROVIDER_UNAVAILABLE`) ; aucune modification.",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PutMapping("/{id}/email")
  public ResponseEntity<?> requestEmailChange(
      @Parameter(description = "Identifiant UUID de la Personne à modifier.") @PathVariable UUID id,
      @RequestBody UpdatePersonEmailRequest request) {
    PersonEmailChangeResult result =
        requestPersonEmailChange.request(
            id, request == null ? new RequestPersonEmailChange(null, null) : request.toCommand());
    return switch (result) {
      case PersonEmailChangeResult.Pending pending ->
          ResponseEntity.status(HttpStatus.ACCEPTED)
              .body(
                  new PendingEmailChangeResponse(
                      pending.pending().pendingEmail(), pending.pending().pendingEmailExpiresAt()));
      case PersonEmailChangeResult.NoChange ignored -> ResponseEntity.noContent().build();
      case PersonEmailChangeResult.Direct direct -> ResponseEntity.ok(response(direct.person()));
    };
  }

  @Operation(
      operationId = "cancelPersonEmailChange",
      summary = "Annuler la demande de changement d'e-mail d'une Personne",
      description =
          "Permet à un détenteur de `person/person/UPDATE` d'annuler la demande de changement"
              + " d'e-mail en attente d'une Personne (`204` idempotent, y compris sans Compte"
              + " utilisateur ou sans demande). L'annulation effective invalide le jeton et écrit"
              + " `PERSON_EMAIL_CHANGE_CANCELLED` avec l'acteur administrateur dans la même"
              + " transaction ; aucune écriture d'audit si aucune demande n'était en attente.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "204",
        description = "Demande annulée ou aucune demande en attente"),
    @ApiResponse(
        responseCode = "400",
        description = "Identifiant mal formé (`INVALID_REQUEST`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton absent, invalide ou expiré (`UNAUTHENTICATED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `person/person/UPDATE` absente, Compte utilisateur absent ou désactivé"
                + " (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Personne introuvable (`PERSON_NOT_FOUND`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @DeleteMapping("/{id}/email")
  public ResponseEntity<Void> cancelEmailChange(
      @Parameter(description = "Identifiant UUID de la Personne concernée.") @PathVariable
          UUID id) {
    cancelPersonEmailChange.cancel(id);
    return ResponseEntity.noContent().build();
  }

  private PersonResponse response(Person person) {
    PendingEmailChangeView pending = pendingEmailChanges.findByPersonId(person.id()).orElse(null);
    return PersonResponse.from(person, pending);
  }
}
