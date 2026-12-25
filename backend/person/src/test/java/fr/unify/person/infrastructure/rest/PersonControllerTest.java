package fr.unify.person.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.person.application.AnonymizePersonUseCase;
import fr.unify.person.application.CreatePersonUseCase;
import fr.unify.person.application.GetPersonUseCase;
import fr.unify.person.application.ListPersonsUseCase;
import fr.unify.person.application.PageResult;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.infrastructure.rest.ApiExceptionHandler;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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
            (actor, personId) -> auditedAnonymizations.add(personId));
    return new PersonController(
        new CreatePersonUseCase(repository, authorization),
        new GetPersonUseCase(repository, authorization),
        new ListPersonsUseCase(repository, authorization),
        anonymizePerson);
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

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }

  private static final class InMemoryPersonRepository implements PersonRepository {

    private final Map<UUID, Person> persons = new HashMap<>();
    private PageResult<Person> page = new PageResult<>(List.of(), 0, 20, 0, 0);

    @Override
    public Person save(Person person) {
      persons.put(person.id(), person);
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
