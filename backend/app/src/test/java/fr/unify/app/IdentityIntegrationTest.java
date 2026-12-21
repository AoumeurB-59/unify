package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.CreateUserAccountUseCase;
import fr.unify.identity.application.PermissionMatrixRepository;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class IdentityIntegrationTest {

  private static final TestIdentityServer IDENTITY = new TestIdentityServer();
  private static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", IDENTITY::issuer);
    registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", IDENTITY::jwkSetUri);
  }

  @AfterAll
  static void closeServers() {
    OTLP.close();
    IDENTITY.close();
  }

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private PersonRepository personRepository;

  @Autowired private UserAccountRepository userAccountRepository;

  @Autowired private PermissionMatrixRepository permissionMatrixRepository;

  @Autowired private CreateUserAccountUseCase createUserAccountUseCase;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    jdbcTemplate.update("delete from user_account_profiles");
    jdbcTemplate.update("delete from user_accounts");
    jdbcTemplate.update("delete from persons");
  }

  @Test
  void migratesIdentitySchemaWithExpectedTablesAndConstraints() {
    Integer appliedMigrations =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version in ('3', '4') and success = true",
            Integer.class);
    List<String> accountColumns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'user_accounts'
            order by ordinal_position
            """,
            String.class);
    List<String> profileColumns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'user_account_profiles'
            order by ordinal_position
            """,
            String.class);
    List<String> matrixColumns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'profile_permissions'
            order by ordinal_position
            """,
            String.class);
    Integer personUniqueConstraint =
        jdbcTemplate.queryForObject(
            "select count(*) from pg_constraint where conname = 'uq_user_accounts_person_id' and contype = 'u'",
            Integer.class);
    Integer subjectUniqueConstraint =
        jdbcTemplate.queryForObject(
            "select count(*) from pg_constraint where conname = 'uq_user_accounts_subject' and contype = 'u'",
            Integer.class);

    assertThat(appliedMigrations).isEqualTo(2);
    assertThat(accountColumns)
        .containsExactly("id", "person_id", "subject", "status", "invitation_status", "created_at");
    assertThat(profileColumns).containsExactly("user_account_id", "profile");
    assertThat(matrixColumns).containsExactly("profile", "module", "feature", "action");
    assertThat(personUniqueConstraint).isEqualTo(1);
    assertThat(subjectUniqueConstraint).isEqualTo(1);
  }

  @Test
  void persistsAccountWithCumulativeProfilesAndEnforcesOneAccountPerPerson() {
    Person person =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie.dupont@example.test", null));

    UserAccount created =
        createAccount(
            person.id(), "  subject-marie  ", Set.of(Profile.ADMINISTRATEUR, Profile.INTERVENANT));

    UserAccount found = userAccountRepository.findBySubject("subject-marie").orElseThrow();
    assertThat(found.id()).isEqualTo(created.id());
    assertThat(found.personId()).isEqualTo(person.id());
    assertThat(found.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(found.invitationStatus()).isEqualTo(InvitationStatus.PENDING);
    assertThat(java.time.Duration.between(found.createdAt(), created.createdAt()).abs())
        .isLessThanOrEqualTo(java.time.Duration.ofNanos(1_000));
    assertThat(found.profiles())
        .containsExactly(Profile.ADMINISTRATEUR, Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
    assertThat(userAccountRepository.existsByPersonId(person.id())).isTrue();
    assertThat(userAccountRepository.existsByPersonId(UUID.randomUUID())).isFalse();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from user_account_profiles where user_account_id = ?",
                Integer.class,
                created.id()))
        .isEqualTo(3);

    assertThatThrownBy(() ->
            userAccountRepository.save(UserAccount.create(person.id(), "subject-other", Set.of())))
        .isInstanceOf(DataIntegrityViolationException.class);

    Person secondPerson =
        personRepository.save(
            Person.create(
                "Martin", "Paul", LocalDate.of(1985, 3, 2), "paul.martin@example.test", null));
    assertThatThrownBy(() ->
            userAccountRepository.save(
                UserAccount.create(secondPerson.id(), "subject-marie", Set.of())))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from user_accounts where person_id = ?",
                Integer.class,
                person.id()))
        .isEqualTo(1);
  }

  @Test
  void restrictsAccountCreationUseCaseToAdministratorAccounts() {
    Person adminPerson =
        personRepository.save(
            Person.create(
                "Admin", "Premier", LocalDate.of(1980, 1, 1), "admin.premier@example.test", null));
    createAccount(adminPerson.id(), "subject-admin", Set.of(Profile.ADMINISTRATEUR));
    Person nonAdminPerson =
        personRepository.save(
            Person.create(
                "Intervenant",
                "Deux",
                LocalDate.of(1985, 2, 2),
                "intervenant.deux@example.test",
                null));
    createAccount(nonAdminPerson.id(), "subject-intervenant", Set.of(Profile.INTERVENANT));
    Person targetPerson =
        personRepository.save(
            Person.create(
                "Cible", "Trois", LocalDate.of(1990, 3, 3), "cible.trois@example.test", null));

    try {
      authenticate("subject-admin");
      UserAccount created =
          createUserAccountUseCase.create(
              targetPerson.id(), "subject-cree", Set.of(Profile.INTERVENANT));
      assertThat(created.profiles()).contains(Profile.INTERVENANT, Profile.ELEVE_ADHERENT);

      authenticate("subject-intervenant");
      Person otherPerson =
          personRepository.save(
              Person.create(
                  "Autre", "Quatre", LocalDate.of(1995, 4, 4), "autre.quatre@example.test", null));
      assertThatThrownBy(() ->
              createUserAccountUseCase.create(
                  otherPerson.id(), "subject-refuse", Set.of(Profile.ADMINISTRATEUR)))
          .isInstanceOf(AccessDeniedException.class);
      assertThat(userAccountRepository.findBySubject("subject-refuse")).isEmpty();
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  @Test
  void seedsProfilePermissionMatrixMatchingDeclaredCatalog() {
    Set<Permission> catalog = new HashSet<>();
    catalog.addAll(IdentityPermissions.all());
    catalog.addAll(PersonPermissions.all());
    List<Map<String, Object>> rows =
        jdbcTemplate.queryForList(
            "select profile, module, feature, action from profile_permissions");
    Set<Permission> seeded = new HashSet<>();
    for (Map<String, Object> row : rows) {
      assertThat(row.get("profile")).isEqualTo(Profile.ADMINISTRATEUR.name());
      seeded.add(
          new Permission(
              (String) row.get("module"),
              (String) row.get("feature"),
              fr.unify.shared.domain.PermissionAction.valueOf((String) row.get("action"))));
    }

    assertThat(seeded).containsExactlyInAnyOrderElementsOf(catalog);
    assertThat(seeded).hasSameSizeAs(catalog);

    Map<Profile, Set<Permission>> matrix =
        permissionMatrixRepository.findPermissionsByProfile(EnumSet.allOf(Profile.class));
    assertThat(matrix).containsOnlyKeys(Profile.ADMINISTRATEUR);
    assertThat(matrix.get(Profile.ADMINISTRATEUR)).containsExactlyInAnyOrderElementsOf(catalog);
  }

  @Test
  void returnsMyProfileWithIdentityEmailAndCumulativeProfiles() {
    Person person =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie.dupont@example.test", null));
    createAccount(
        person.id(),
        "subject-me",
        Set.of(Profile.ADMINISTRATEUR, Profile.PARENT_RESPONSABLE_LEGAL));

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-me"))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("personId").asString()).isEqualTo(person.id().toString());
    assertThat(body.path("lastName").asString()).isEqualTo("Dupont");
    assertThat(body.path("firstName").asString()).isEqualTo("Marie");
    assertThat(body.path("birthDate").asString()).isEqualTo("1990-05-12");
    assertThat(body.path("email").asString()).isEqualTo("marie.dupont@example.test");
    assertThat(body.path("profiles").toString())
        .isEqualTo("[\"ADMINISTRATEUR\",\"ELEVE_ADHERENT\",\"PARENT_RESPONSABLE_LEGAL\"]");
  }

  @Test
  void returnsProfileErrorsForMissingOrDisabledAccount() {
    Person person =
        personRepository.save(
            Person.create(
                "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie.dupont@example.test", null));
    createAccount(person.id(), "subject-disabled", Set.of());
    jdbcTemplate.update(
        "update user_accounts set status = 'DISABLED' where subject = 'subject-disabled'");

    EntityExchangeResult<String> disabled = getMe(IDENTITY.tokenFor("subject-disabled"));
    assertThat(disabled.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(body(disabled).path("code").asString()).isEqualTo("ACCESS_DENIED");

    EntityExchangeResult<String> missing = getMe(IDENTITY.tokenFor("subject-inconnu"));
    assertThat(missing.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(body(missing).path("code").asString()).isEqualTo("ACCOUNT_NOT_FOUND");

    client.get().uri("/api/v1/me").exchange().expectStatus().isUnauthorized();
  }

  @Test
  void exposesProfileOperationsAndForbiddenResponsesInRuntimeOpenApiDocument() {
    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/v3/api-docs")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode document = body(response);
    assertThat(document.path("paths").path("/api/v1/me").path("get").path("operationId").asString())
        .isEqualTo("getMyProfile");
    assertThat(document.path("components").path("schemas").has("MyProfileResponse")).isTrue();
    assertThat(
            document
                .path("components")
                .path("schemas")
                .path("MyProfileResponse")
                .path("properties")
                .has("birthDate"))
        .isTrue();
    assertThat(
            document.path("paths").path("/api/v1/persons").path("get").path("responses").has("403"))
        .isTrue();
    Set<String> profileValues =
        new HashSet<>(
            document
                .path("components")
                .path("schemas")
                .path("MyProfileResponse")
                .path("properties")
                .path("profiles")
                .path("items")
                .path("enum")
                .valueStream()
                .map(JsonNode::asString)
                .collect(Collectors.toSet()));
    assertThat(profileValues)
        .containsExactlyInAnyOrder(
            "ADMINISTRATEUR",
            "PERSONNEL_ADMINISTRATIF",
            "INTERVENANT",
            "ELEVE_ADHERENT",
            "PARENT_RESPONSABLE_LEGAL");
  }

  private UserAccount createAccount(UUID personId, String subject, Set<Profile> profiles) {
    return userAccountRepository.save(UserAccount.create(personId, subject, profiles));
  }

  private static void authenticate(String subject) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(subject, null, List.of()));
  }

  private EntityExchangeResult<String> getMe(String token) {
    return client
        .get()
        .uri("/api/v1/me")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectBody(String.class)
        .returnResult();
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
