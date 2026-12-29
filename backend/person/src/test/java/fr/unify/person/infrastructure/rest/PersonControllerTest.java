package fr.unify.person.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.person.application.AnonymizePersonUseCase;
import fr.unify.person.application.CancelPersonEmailChangeUseCase;
import fr.unify.person.application.CreatePersonUseCase;
import fr.unify.person.application.GetPersonUseCase;
import fr.unify.person.application.ListPersonsUseCase;
import fr.unify.person.application.PageResult;
import fr.unify.person.application.PendingEmailChangeView;
import fr.unify.person.application.PersonEmailAdministrationPort;
import fr.unify.person.application.PersonIdentityProviderUnavailableException;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.application.RequestPersonEmailChangeUseCase;
import fr.unify.person.application.UpdatePersonUseCase;
import fr.unify.person.application.ValidatedEmailChange;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonValidationException;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.infrastructure.rest.ApiExceptionHandler;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class PersonControllerTest {

  private final InMemoryPersonRepository repository = new InMemoryPersonRepository();
  private final List<UUID> auditedAnonymizations = new ArrayList<>();
  private final List<UUID> auditedUpdates = new ArrayList<>();
  private final List<String> auditedUpdateFields = new ArrayList<>();
  private final Map<UUID, PendingEmailChangeView> pendingEmailChanges = new HashMap<>();
  private final TestEmailAdministration emailAdministration = new TestEmailAdministration();
  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    PersonController controller = controller(permission -> {});
    client =
        RestTestClient.bindToController(controller)
            .configureServer(builder ->
                builder.setControllerAdvice(
                    new PersonExceptionHandler(), new ApiExceptionHandler()))
            .build();
  }

  private PersonController controller(AuthorizationPort authorization) {
    AnonymizePersonUseCase anonymizePerson =
        new AnonymizePersonUseCase(
            repository,
            authorization,
            () -> Optional.of("subject-admin"),
            (personId, email, name) -> {},
            personId -> {},
            (actor, personId) -> auditedAnonymizations.add(personId));
    UpdatePersonUseCase updatePerson =
        new UpdatePersonUseCase(
            repository,
            authorization,
            () -> Optional.of("subject-admin"),
            (actor, personId, changedFields) -> {
              auditedUpdates.add(personId);
              auditedUpdateFields.addAll(changedFields);
            });
    RequestPersonEmailChangeUseCase requestEmailChange =
        new RequestPersonEmailChangeUseCase(
            repository,
            authorization,
            () -> Optional.of("subject-admin"),
            (actor, personId, changedFields) -> {
              auditedUpdates.add(personId);
              auditedUpdateFields.addAll(changedFields);
            },
            emailAdministration,
            personId -> {});
    CancelPersonEmailChangeUseCase cancelEmailChange =
        new CancelPersonEmailChangeUseCase(
            repository, authorization, () -> Optional.of("subject-admin"), emailAdministration);
    return new PersonController(
        new CreatePersonUseCase(repository, authorization),
        new GetPersonUseCase(repository, authorization),
        new ListPersonsUseCase(repository, authorization),
        updatePerson,
        anonymizePerson,
        requestEmailChange,
        cancelEmailChange,
        personId -> Optional.ofNullable(pendingEmailChanges.get(personId)));
  }

  @Test
  void createsPersonWithCreatedStatusAndLocation() {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":" Dupont ","firstName":"Marie","birthDate":"1990-05-12",
                 "email":" Marie.Dupont@Example.TEST ","phone":"0612345678"}
                """)
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    UUID id = UUID.fromString(body.path("id").asString());
    assertThat(response.getResponseHeaders().getFirst(HttpHeaders.LOCATION))
        .isEqualTo("/api/v1/persons/" + id);
    assertThat(body.path("lastName").asString()).isEqualTo("Dupont");
    assertThat(body.path("email").asString()).isEqualTo("marie.dupont@example.test");
  }

  @Test
  void listsPersonsWithPaginationAndSearch() {
    repository.page =
        new PageResult<>(
            List.of(
                Person.create(
                    "Dupont",
                    "Marie",
                    java.time.LocalDate.of(1990, 5, 12),
                    "marie@example.test",
                    null)),
            1,
            5,
            6,
            2);

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/persons?page=1&size=5&search=dupont")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("items").get(0).path("lastName").asString()).isEqualTo("Dupont");
    assertThat(body.path("page").asInt()).isEqualTo(1);
    assertThat(body.path("size").asInt()).isEqualTo(5);
    assertThat(body.path("totalElements").asLong()).isEqualTo(6);
    assertThat(body.path("totalPages").asInt()).isEqualTo(2);
  }

  @Test
  void returnsPersonDetail() {
    Person person =
        repository.save(
            Person.create(
                "Dupont",
                "Marie",
                java.time.LocalDate.of(1990, 5, 12),
                "marie@example.test",
                null));

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/persons/{id}", person.id())
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("id").asString()).isEqualTo(person.id().toString());
  }

  @Test
  void mapsNotFoundToStableCode() {
    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/persons/{id}", UUID.randomUUID())
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_NOT_FOUND");
  }

  @Test
  void mapsDuplicateEmailToConflictCode() {
    repository.save(
        Person.create(
            "Dupont", "Marie", java.time.LocalDate.of(1990, 5, 12), "marie@example.test", null));

    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"Autre","firstName":"Personne","birthDate":"1985-03-02",
                 "email":"marie@example.test"}
                """)
            .exchange()
            .expectStatus()
            .isEqualTo(HttpStatus.CONFLICT)
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_EMAIL_ALREADY_EXISTS");
  }

  @Test
  void mapsValidationErrorsToStableDetails() {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"","firstName":"Marie","birthDate":"2999-01-01",
                 "email":"pas-un-email"}
                """)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body.path("details").size()).isEqualTo(3);
    assertThat(body.path("details").get(0).path("field").asString()).isEqualTo("lastName");
    assertThat(body.path("details").get(0).path("code").asString()).isEqualTo("REQUIRED");
  }

  @Test
  void mapsMalformedRequestToInvalidRequestCode() {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("INVALID_REQUEST");
  }

  @Test
  void mapsDeniedPermissionToForbiddenWithStableCode() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("Permission refusée");
        };
    RestTestClient deniedClient =
        RestTestClient.bindToController(controller(denying))
            .configureServer(builder ->
                builder.setControllerAdvice(
                    new PersonExceptionHandler(), new ApiExceptionHandler()))
            .build();

    EntityExchangeResult<String> response =
        deniedClient
            .get()
            .uri("/api/v1/persons")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("ACCESS_DENIED");
  }

  @Test
  void anonymizesPersonAndReturnsIrreversiblyAnonymizedDetail() {
    Person person =
        repository.save(
            Person.create(
                "Dupont",
                "Marie",
                LocalDate.of(1990, 5, 12),
                "marie.dupont@example.test",
                "0612345678"));

    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{id}/anonymize", person.id())
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("id").asString()).isEqualTo(person.id().toString());
    assertThat(body.path("lastName").asString()).isNotBlank().isNotEqualTo("Dupont");
    assertThat(body.path("firstName").asString()).isNotBlank().isNotEqualTo("Marie");
    assertThat(body.path("birthDate").asString()).isNotEqualTo("1990-05-12");
    assertThat(body.path("email").asString()).isNotEqualTo("marie.dupont@example.test");
    assertThat(body.path("phone").isNull()).isTrue();
    assertThat(repository.findById(person.id()).orElseThrow().lastName())
        .isEqualTo(body.path("lastName").asString());
    assertThat(auditedAnonymizations).containsExactly(person.id());
  }

  @Test
  void mapsAnonymizeDeniedPermissionToForbiddenWithStableCode() {
    Person person =
        repository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie.dupont@example.test", null));
    RestTestClient deniedClient =
        RestTestClient.bindToController(
                controller(permission -> {
                  throw new AccessDeniedException("Permission refusée");
                }))
            .configureServer(builder ->
                builder.setControllerAdvice(
                    new PersonExceptionHandler(), new ApiExceptionHandler()))
            .build();

    EntityExchangeResult<String> response =
        deniedClient
            .post()
            .uri("/api/v1/persons/{id}/anonymize", person.id())
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("ACCESS_DENIED");
    assertThat(repository.findById(person.id()).orElseThrow().lastName()).isEqualTo("Dupont");
    assertThat(auditedAnonymizations).isEmpty();
  }

  @Test
  void updatesOnlyEditableFieldsAndReturnsUpdatedDetail() {
    Person person =
        repository.save(
            Person.create(
                "Dupont",
                "Marie",
                LocalDate.of(1990, 5, 12),
                "marie.dupont@example.test",
                "0612345678"));

    EntityExchangeResult<String> response =
        client
            .put()
            .uri("/api/v1/persons/{id}", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"id":"%s","lastName":"  Martin  ","firstName":" Claire ","birthDate":"2000-01-01",
                 "email":"pirate@example.test","phone":"  0711223344  "}
                """
                    .formatted(UUID.randomUUID()))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("id").asString()).isEqualTo(person.id().toString());
    assertThat(body.path("lastName").asString()).isEqualTo("Martin");
    assertThat(body.path("firstName").asString()).isEqualTo("Claire");
    assertThat(body.path("birthDate").asString()).isEqualTo("2000-01-01");
    assertThat(body.path("email").asString()).isEqualTo("marie.dupont@example.test");
    assertThat(body.path("phone").asString()).isEqualTo("0711223344");
    Person stored = repository.findById(person.id()).orElseThrow();
    assertThat(stored.lastName()).isEqualTo("Martin");
    assertThat(stored.birthDate()).isEqualTo(LocalDate.of(2000, 1, 1));
    assertThat(stored.email()).isEqualTo("marie.dupont@example.test");
    assertThat(auditedUpdates).containsExactly(person.id());
    assertThat(auditedUpdateFields).containsExactly("lastName", "firstName", "birthDate", "phone");
  }

  @Test
  void treatsUnchangedUpdateAsNoOpWithoutAudit() {
    Person person =
        repository.save(
            Person.create(
                "Dupont",
                "Marie",
                LocalDate.of(1990, 5, 12),
                "marie.dupont@example.test",
                "0612345678"));

    client
        .put()
        .uri("/api/v1/persons/{id}", person.id())
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"lastName":" Dupont ","firstName":"Marie","birthDate":"1990-05-12","phone":"0612345678"}
            """)
        .exchange()
        .expectStatus()
        .isOk();

    assertThat(auditedUpdates).isEmpty();
  }

  @Test
  void mapsAnonymizedPersonUpdateToConflictCode() {
    Person anonymized =
        repository.save(
            Person.create(
                    "Dupont",
                    "Marie",
                    LocalDate.of(1990, 5, 12),
                    "marie.dupont@example.test",
                    "0612345678")
                .anonymize());

    EntityExchangeResult<String> response =
        client
            .put()
            .uri("/api/v1/persons/{id}", anonymized.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
                """)
            .exchange()
            .expectStatus()
            .isEqualTo(HttpStatus.CONFLICT)
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_ANONYMIZED");
    assertThat(auditedUpdates).isEmpty();
  }

  @Test
  void mapsUpdateValidationErrorsAndMalformedRequests() {
    Person person =
        repository.save(
            Person.create(
                "Dupont",
                "Marie",
                LocalDate.of(1990, 5, 12),
                "marie.dupont@example.test",
                "0612345678"));

    EntityExchangeResult<String> validation =
        client
            .put()
            .uri("/api/v1/persons/{id}", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"   ","firstName":"%s","birthDate":"1990-05-12","phone":"%s"}
                """
                    .formatted("a".repeat(201), "0".repeat(41)))
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode validationBody = body(validation);
    assertThat(validationBody.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(validationBody.path("details").size()).isEqualTo(3);

    EntityExchangeResult<String> malformed =
        client
            .put()
            .uri("/api/v1/persons/{id}", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body("{")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(malformed).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> invalidUuid =
        client
            .put()
            .uri("/api/v1/persons/pas-un-uuid")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
                """)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(invalidUuid).path("code").asString()).isEqualTo("INVALID_REQUEST");
    assertThat(repository.findById(person.id()).orElseThrow().lastName()).isEqualTo("Dupont");
    assertThat(auditedUpdates).isEmpty();
  }

  @Test
  void mapsUpdateDeniedPermissionToForbiddenWithoutWritingOrAuditing() {
    Person person =
        repository.save(
            Person.create(
                "Dupont",
                "Marie",
                LocalDate.of(1990, 5, 12),
                "marie.dupont@example.test",
                "0612345678"));
    RestTestClient deniedClient =
        RestTestClient.bindToController(
                controller(permission -> {
                  throw new AccessDeniedException("Permission refusée");
                }))
            .configureServer(builder ->
                builder.setControllerAdvice(
                    new PersonExceptionHandler(), new ApiExceptionHandler()))
            .build();

    EntityExchangeResult<String> response =
        deniedClient
            .put()
            .uri("/api/v1/persons/{id}", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
                """)
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("ACCESS_DENIED");
    assertThat(repository.findById(person.id()).orElseThrow().lastName()).isEqualTo("Dupont");
    assertThat(auditedUpdates).isEmpty();
  }

  @Test
  void mapsBirthDateValidationErrorsToStableCodes() {
    Person person =
        repository.save(
            Person.create(
                "Dupont",
                "Marie",
                LocalDate.of(1990, 5, 12),
                "marie.dupont@example.test",
                "0612345678"));

    EntityExchangeResult<String> missing =
        client
            .put()
            .uri("/api/v1/persons/{id}", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"Dupont","firstName":"Marie","phone":null}
                """)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(missing).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body(missing).path("details").get(0).path("field").asString())
        .isEqualTo("birthDate");
    assertThat(body(missing).path("details").get(0).path("code").asString()).isEqualTo("REQUIRED");

    EntityExchangeResult<String> future =
        client
            .put()
            .uri("/api/v1/persons/{id}", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"Dupont","firstName":"Marie","birthDate":"2999-01-01","phone":null}
                """)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(future).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body(future).path("details").get(0).path("field").asString()).isEqualTo("birthDate");
    assertThat(body(future).path("details").get(0).path("code").asString())
        .isEqualTo("INVALID_BIRTH_DATE");

    assertThat(auditedUpdates).isEmpty();
    assertThat(repository.findById(person.id()).orElseThrow().birthDate())
        .isEqualTo(LocalDate.of(1990, 5, 12));
  }

  @Test
  void mapsAnonymizeUnknownPersonToNotFound() {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{id}/anonymize", UUID.randomUUID())
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_NOT_FOUND");
  }

  @Test
  void returnsPendingEmailFieldsOnDetailAndAfterUpdate() {
    Person person =
        repository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null));
    PendingEmailChangeView pending =
        new PendingEmailChangeView("nouvelle@example.test", Instant.parse("2026-12-27T10:00:00Z"));
    pendingEmailChanges.put(person.id(), pending);

    JsonNode detail =
        body(
            client
                .get()
                .uri("/api/v1/persons/{id}", person.id())
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(detail.path("pendingEmail").asString()).isEqualTo("nouvelle@example.test");
    assertThat(detail.path("pendingEmailExpiresAt").asString()).isEqualTo("2026-12-27T10:00:00Z");

    JsonNode updated =
        body(
            client
                .put()
                .uri("/api/v1/persons/{id}", person.id())
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
                    """)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(updated.path("pendingEmail").asString()).isEqualTo("nouvelle@example.test");
    assertThat(updated.path("pendingEmailExpiresAt").asString()).isEqualTo("2026-12-27T10:00:00Z");
  }

  @Test
  void updatesEmailDirectlyForPersonWithoutAccountAndAuditsEmailField() {
    Person person =
        repository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null));
    int savesBefore = repository.savedEmails().size();

    EntityExchangeResult<String> response =
        client
            .put()
            .uri("/api/v1/persons/{id}/email", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"email":"  Nouvelle.Adresse@Example.TEST ","language":"ar"}
                """)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("email").asString()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(body.path("pendingEmail").isNull()).isTrue();
    assertThat(body.path("pendingEmailExpiresAt").isNull()).isTrue();
    assertThat(repository.findById(person.id()).orElseThrow().email())
        .isEqualTo("nouvelle.adresse@example.test");
    assertThat(auditedUpdates).containsExactly(person.id());
    assertThat(auditedUpdateFields).containsExactly("email");
    assertThat(emailAdministration.deferredRequests).isEmpty();
    assertThat(repository.savedEmails()).hasSize(savesBefore + 1);
    assertThat(repository.savedEmails().getLast()).isEqualTo("nouvelle.adresse@example.test");
  }

  @Test
  void treatsSameEmailForPersonWithoutAccountAsUnchangedWithOk() {
    Person person =
        repository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null));
    int savesBefore = repository.savedEmails().size();

    client
        .put()
        .uri("/api/v1/persons/{id}/email", person.id())
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"email":" MARIE@Example.TEST "}
            """)
        .exchange()
        .expectStatus()
        .isOk();

    assertThat(repository.savedEmails()).hasSize(savesBefore);
    assertThat(auditedUpdates).isEmpty();
  }

  @Test
  void acceptsDeferredRequestForPersonWithAccountWithAcceptedStatus() {
    Person person =
        repository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null));
    emailAdministration.linkedAccounts.add(person.id());
    emailAdministration.deferredPending =
        Optional.of(
            new PendingEmailChangeView(
                "nouvelle@example.test", Instant.parse("2026-12-27T10:00:00Z")));

    EntityExchangeResult<String> response =
        client
            .put()
            .uri("/api/v1/persons/{id}/email", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"email":"nouvelle@example.test","language":"ar"}
                """)
            .exchange()
            .expectStatus()
            .isAccepted()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("pendingEmail").asString()).isEqualTo("nouvelle@example.test");
    assertThat(body.path("pendingEmailExpiresAt").asString()).isEqualTo("2026-12-27T10:00:00Z");
    assertThat(repository.findById(person.id()).orElseThrow().email())
        .isEqualTo("marie@example.test");
    assertThat(emailAdministration.deferredRequests)
        .containsExactly(
            new TestEmailAdministration.DeferredRequest(
                person.id(), "nouvelle@example.test", "ar", "subject-admin"));
  }

  @Test
  void returnsNoContentWhenDeferredRequestTargetsCurrentAddress() {
    Person person =
        repository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null));
    emailAdministration.linkedAccounts.add(person.id());
    emailAdministration.deferredPending = Optional.empty();

    client
        .delete()
        .uri("/api/v1/persons/{id}/email", person.id())
        .exchange()
        .expectStatus()
        .isNoContent();
    client
        .put()
        .uri("/api/v1/persons/{id}/email", person.id())
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"email":"marie@example.test"}
            """)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(emailAdministration.cancels)
        .containsExactly(new TestEmailAdministration.CancelCall(person.id(), "subject-admin"));
  }

  @Test
  void mapsEmailValidationErrorsProviderOutageAndUnknownPersonOnEmailEndpoint() {
    Person person =
        repository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null));

    EntityExchangeResult<String> validation =
        client
            .put()
            .uri("/api/v1/persons/{id}/email", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"email":"pas-un-email","language":"de"}
                """)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(validation).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body(validation).path("details").size()).isEqualTo(2);

    emailAdministration.failProvider = true;
    EntityExchangeResult<String> unavailable =
        client
            .put()
            .uri("/api/v1/persons/{id}/email", person.id())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"email":"nouvelle@example.test"}
                """)
            .exchange()
            .expectStatus()
            .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unavailable).path("code").asString())
        .isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");

    EntityExchangeResult<String> unknown =
        client
            .put()
            .uri("/api/v1/persons/{id}/email", UUID.randomUUID())
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"email":"nouvelle@example.test"}
                """)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknown).path("code").asString()).isEqualTo("PERSON_NOT_FOUND");

    EntityExchangeResult<String> unknownDelete =
        client
            .delete()
            .uri("/api/v1/persons/{id}/email", UUID.randomUUID())
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknownDelete).path("code").asString()).isEqualTo("PERSON_NOT_FOUND");
  }

  @Test
  void mapsEmailEndpointDeniedPermissionToForbidden() {
    Person person =
        repository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null));
    RestTestClient deniedClient =
        RestTestClient.bindToController(
                controller(permission -> {
                  throw new AccessDeniedException("Permission refusée");
                }))
            .configureServer(builder ->
                builder.setControllerAdvice(
                    new PersonExceptionHandler(), new ApiExceptionHandler()))
            .build();

    deniedClient
        .put()
        .uri("/api/v1/persons/{id}/email", person.id())
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"email":"nouvelle@example.test"}
            """)
        .exchange()
        .expectStatus()
        .isForbidden();
    deniedClient
        .delete()
        .uri("/api/v1/persons/{id}/email", person.id())
        .exchange()
        .expectStatus()
        .isForbidden();
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }

  private final class TestEmailAdministration implements PersonEmailAdministrationPort {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private final Set<UUID> linkedAccounts = new HashSet<>();
    private final List<DeferredRequest> deferredRequests = new ArrayList<>();
    private final List<CancelCall> cancels = new ArrayList<>();
    private Optional<PendingEmailChangeView> deferredPending = Optional.empty();
    private boolean failProvider;

    @Override
    public ValidatedEmailChange validateEmailChange(String email, String language) {
      if (failProvider) {
        throw new PersonIdentityProviderUnavailableException();
      }
      List<PersonFieldError> errors = new ArrayList<>();
      String normalizedEmail = normalizeEmail(email, errors);
      String normalizedLanguage = normalizeLanguage(language, errors);
      if (!errors.isEmpty()) {
        throw new PersonValidationException(errors);
      }
      return new ValidatedEmailChange(normalizedEmail, normalizedLanguage);
    }

    @Override
    public boolean hasLinkedAccount(UUID personId) {
      return linkedAccounts.contains(personId);
    }

    @Override
    public Optional<PendingEmailChangeView> requestDeferredEmailChange(
        UUID personId, ValidatedEmailChange validated, String actor) {
      if (failProvider) {
        throw new PersonIdentityProviderUnavailableException();
      }
      deferredRequests.add(
          new DeferredRequest(personId, validated.email(), validated.language(), actor));
      return deferredPending;
    }

    @Override
    public void cancelPendingEmailChange(UUID personId, String actor) {
      cancels.add(new CancelCall(personId, actor));
    }

    @Override
    public boolean isEmailTakenOutside(UUID personId, String email) {
      if (failProvider) {
        throw new PersonIdentityProviderUnavailableException();
      }
      return false;
    }

    private String normalizeEmail(String email, List<PersonFieldError> errors) {
      if (email == null || email.isBlank()) {
        errors.add(new PersonFieldError("email", PersonFieldError.REQUIRED));
        return null;
      }
      String normalized = email.trim().toLowerCase(Locale.ROOT);
      if (normalized.length() > 320) {
        errors.add(new PersonFieldError("email", PersonFieldError.TOO_LONG));
      } else if (!EMAIL_PATTERN.matcher(normalized).matches()) {
        errors.add(new PersonFieldError("email", PersonFieldError.INVALID_EMAIL));
      }
      return normalized;
    }

    private String normalizeLanguage(String language, List<PersonFieldError> errors) {
      if (language == null) {
        return "fr";
      }
      String normalized = language.trim().toLowerCase(Locale.ROOT);
      if (!normalized.equals("fr") && !normalized.equals("ar") && !normalized.equals("en")) {
        errors.add(new PersonFieldError("language", "INVALID_LANGUAGE"));
        return null;
      }
      return normalized;
    }

    record DeferredRequest(UUID personId, String email, String language, String actor) {}

    record CancelCall(UUID personId, String actor) {}
  }

  private static final class InMemoryPersonRepository implements PersonRepository {

    private final Map<UUID, Person> persons = new HashMap<>();
    private final List<String> savedEmails = new ArrayList<>();
    private PageResult<Person> page = new PageResult<>(List.of(), 0, 20, 0, 0);

    List<String> savedEmails() {
      return List.copyOf(savedEmails);
    }

    @Override
    public Person save(Person person) {
      persons.put(person.id(), person);
      savedEmails.add(person.email());
      return person;
    }

    @Override
    public Optional<Person> findById(UUID id) {
      return Optional.ofNullable(persons.get(id));
    }

    @Override
    public List<Person> findAll() {
      return List.copyOf(persons.values());
    }

    @Override
    public boolean existsByEmail(String email) {
      return persons.values().stream().anyMatch(person -> person.email().equals(email));
    }

    @Override
    public Optional<Person> findByEmail(String email) {
      return persons.values().stream().filter(person -> person.email().equals(email)).findFirst();
    }

    @Override
    public PageResult<Person> findAll(int page, int size, String search) {
      return this.page;
    }
  }
}
