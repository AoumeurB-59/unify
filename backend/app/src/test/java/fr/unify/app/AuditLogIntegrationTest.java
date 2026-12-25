package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.AuditChainVerification;
import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.application.BootstrapAdministratorCommand;
import fr.unify.identity.application.BootstrapAdministratorResult;
import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import fr.unify.identity.application.BootstrapStatus;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditLogIntegrationTest extends SharedIntegrationTest {

  private static final String PSEUDONYM_KEY = "change-me-local-dev";
  private static final String APP_USER = "unify_app";
  private static final String APP_PASSWORD = "unify-app-test-password";
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final KeycloakAdminStub KEYCLOAK = SharedTestInfrastructure.KEYCLOAK;
  private static final OtlpCaptureServer OTLP = SharedTestInfrastructure.OTLP;

  private static final PostgreSQLContainer<?> POSTGRES = SharedTestInfrastructure.POSTGRES;

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PersonRepository personRepository;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private AuditLogRepository auditLogRepository;
  @Autowired private AuditLogRecorder auditLogRecorder;
  @Autowired private VerifyAuditChainUseCase verifyAuditChainUseCase;
  @Autowired private BootstrapFirstAdministratorUseCase bootstrapFirstAdministratorUseCase;
  @Autowired private PlatformTransactionManager transactionManager;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    SharedTestInfrastructure.resetState();
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    jdbcTemplate.update("delete from user_account_profiles");
    jdbcTemplate.update("delete from user_accounts");
    jdbcTemplate.update("delete from persons");
  }

  @Test
  void migratesAuditSchemaAndEnforcesAppendOnlyPrivileges() {
    int appliedMigrations = appliedMigrationsFromHistory();
    List<String> columns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'audit_logs'
            order by ordinal_position
            """,
            String.class);
    Boolean isSuperuser =
        jdbcTemplate.queryForObject(
            "select rolsuper from pg_roles where rolname = current_user", Boolean.class);

    assertThat(appliedMigrations).isEqualTo(2);
    assertThat(columns)
        .containsExactly(
            "id",
            "sequence",
            "occurred_at",
            "actor",
            "event_type",
            "person_pseudonym",
            "correlation_id",
            "details",
            "previous_hash",
            "entry_hash");
    assertThat(isSuperuser).isFalse();
    assertThat(hasPrivilege("SELECT")).isTrue();
    assertThat(hasPrivilege("INSERT")).isTrue();
    assertThat(hasPrivilege("UPDATE")).isFalse();
    assertThat(hasPrivilege("DELETE")).isFalse();
    assertThat(hasPrivilege("TRUNCATE")).isFalse();

    assertThatThrownBy(
            () -> jdbcTemplate.update("update audit_logs set actor = 'intrus' where sequence = -1"))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("permission denied");
    assertThatThrownBy(() -> jdbcTemplate.update("delete from audit_logs where sequence = -1"))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("permission denied");
  }

  @Test
  void bootstrapRecordsSensitiveActionOnceWithPseudonymizedPersonAndCorrelation() {
    BootstrapAdministratorCommand command =
        new BootstrapAdministratorCommand(
            "Admin", "Audit", LocalDate.of(1980, 1, 1), "admin.audit@example.test", null);

    BootstrapAdministratorResult result = bootstrapFirstAdministratorUseCase.bootstrap(command);

    assertThat(result.status()).isEqualTo(BootstrapStatus.CREATED);
    List<AuditEntry> entries = auditLogRepository.findAllOrderedBySequence();
    AuditEntry recorded = entries.get(entries.size() - 1);
    assertThat(recorded.eventType()).isEqualTo(AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED);
    assertThat(recorded.actor()).isEqualTo("system");
    assertThat(recorded.personPseudonym()).isEqualTo(expectedPseudonym(result.personId()));
    assertThat(recorded.personPseudonym()).isNotEqualTo(result.personId().toString());
    assertThat(recorded.correlationId()).isNotBlank();
    assertThat(recorded.occurredAt()).isNotNull();
    assertThat(recorded.hash()).hasSize(64);
    assertThat(recorded.hash()).isEqualTo(recorded.recalculateHash());
    if (entries.size() > 1) {
      assertThat(recorded.previousHash()).isEqualTo(entries.get(entries.size() - 2).hash());
    } else {
      assertThat(recorded.previousHash()).isNull();
    }

    long countBeforeRerun = countAuditEntries();
    BootstrapAdministratorResult rerun = bootstrapFirstAdministratorUseCase.bootstrap(command);

    assertThat(rerun.status()).isEqualTo(BootstrapStatus.ALREADY_INITIALIZED);
    assertThat(countAuditEntries()).isEqualTo(countBeforeRerun);
  }

  @Test
  void significantAccessDenialsProduceAuditEntriesThroughApi() throws Exception {
    Person nonAdminPerson =
        personRepository.save(
            Person.create(
                "Refus",
                "Intervenant",
                LocalDate.of(1985, 2, 2),
                "refus.intervenant@example.test",
                null));
    userAccountRepository.save(
        UserAccount.create(
                nonAdminPerson.id(), "subject-refus", java.util.Set.of(Profile.INTERVENANT))
            .acceptInvitation());
    Person disabledPerson =
        personRepository.save(
            Person.create(
                "Refus",
                "Desactive",
                LocalDate.of(1986, 3, 3),
                "refus.desactive@example.test",
                null));
    userAccountRepository.save(
        UserAccount.create(
            disabledPerson.id(), "subject-desactive", java.util.Set.of(Profile.ADMINISTRATEUR)));
    jdbcTemplate.update(
        "update user_accounts set status = 'DISABLED' where subject = 'subject-desactive'");

    long beforeList = maxSequence();
    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-refus"))
        .exchange()
        .expectStatus()
        .isForbidden();
    AuditEntry missingPermission = singleEntryAfter(beforeList);
    assertThat(missingPermission.eventType()).isEqualTo(AuditEventType.ACCESS_DENIED);
    assertThat(missingPermission.actor()).isEqualTo("subject-refus");
    assertThat(missingPermission.personPseudonym())
        .isEqualTo(expectedPseudonym(nonAdminPerson.id()));
    assertThat(missingPermission.details())
        .containsEntry("reason", "MISSING_PERMISSION")
        .containsEntry("permission", "person/person/READ");
    assertThat(missingPermission.correlationId()).isNotBlank();

    long beforeMe = maxSequence();
    client
        .get()
        .uri("/api/v1/me")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-desactive"))
        .exchange()
        .expectStatus()
        .isForbidden();
    AuditEntry disabled = singleEntryAfter(beforeMe);
    assertThat(disabled.actor()).isEqualTo("subject-desactive");
    assertThat(disabled.personPseudonym()).isEqualTo(expectedPseudonym(disabledPerson.id()));
    assertThat(disabled.details()).containsEntry("reason", "ACCOUNT_DISABLED");

    long beforeUnknown = maxSequence();
    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-sans-compte"))
        .exchange()
        .expectStatus()
        .isForbidden();
    AuditEntry noAccount = singleEntryAfter(beforeUnknown);
    assertThat(noAccount.actor()).isEqualTo("subject-sans-compte");
    assertThat(noAccount.personPseudonym()).isNull();
    assertThat(noAccount.details()).containsEntry("reason", "NO_ACCOUNT");
  }

  @Test
  void listsAuditLogForAdministratorWithPeriodTypePersonAndPaginationFilters() throws Exception {
    BootstrapAdministratorResult admin =
        bootstrapFirstAdministratorUseCase.bootstrap(
            new BootstrapAdministratorCommand(
                "Admin", "Liste", LocalDate.of(1980, 1, 1), "admin.liste@example.test", null));
    String adminToken = IDENTITY.tokenFor(admin.subject());

    Person deniedPerson =
        personRepository.save(
            Person.create(
                "Liste", "Refuse", LocalDate.of(1990, 4, 4), "liste.refuse@example.test", null));
    userAccountRepository.save(
        UserAccount.create(
                deniedPerson.id(), "subject-liste-refus", java.util.Set.of(Profile.INTERVENANT))
            .acceptInvitation());
    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-liste-refus"))
        .exchange()
        .expectStatus()
        .isForbidden();

    List<AuditEntry> entries = auditLogRepository.findAllOrderedBySequence();
    AuditEntry denial =
        entries.stream()
            .filter(entry ->
                entry.eventType() == AuditEventType.ACCESS_DENIED
                    && entry.actor().equals("subject-liste-refus"))
            .reduce((first, second) -> second)
            .orElseThrow();
    AuditEntry bootstrap =
        entries.stream()
            .filter(entry ->
                entry.eventType() == AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED
                    && entry.personPseudonym().equals(expectedPseudonym(admin.personId())))
            .reduce((first, second) -> second)
            .orElseThrow();

    EntityExchangeResult<String> all =
        client
            .get()
            .uri("/api/v1/audit-log?page=0&size=20")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    JsonNode allBody = body(all);
    assertThat(allBody.path("page").asInt()).isZero();
    assertThat(allBody.path("size").asInt()).isEqualTo(20);
    assertThat(allBody.path("totalElements").asLong()).isGreaterThanOrEqualTo(2);
    JsonNode first = allBody.path("items").get(0);
    assertThat(first.has("id")).isTrue();
    assertThat(first.has("sequence")).isTrue();
    assertThat(first.has("occurredAt")).isTrue();
    assertThat(first.has("actor")).isTrue();
    assertThat(first.has("actorFirstName")).isTrue();
    assertThat(first.has("actorLastName")).isTrue();
    assertThat(first.has("eventType")).isTrue();
    assertThat(first.has("personPseudonym")).isTrue();
    assertThat(first.has("personFirstName")).isTrue();
    assertThat(first.has("personLastName")).isTrue();
    assertThat(first.has("correlationId")).isTrue();
    assertThat(first.has("details")).isTrue();
    assertThat(first.has("previousHash")).isTrue();
    assertThat(first.has("hash")).isTrue();
    long previousSequence = Long.MAX_VALUE;
    for (JsonNode item : allBody.path("items")) {
      assertThat(item.path("sequence").asLong()).isLessThan(previousSequence);
      previousSequence = item.path("sequence").asLong();
    }

    JsonNode filteredByTypeAndPerson =
        body(
            client
                .get()
                .uri("/api/v1/audit-log?eventType=ACCESS_DENIED&personId=" + deniedPerson.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(filteredByTypeAndPerson.path("totalElements").asLong()).isGreaterThanOrEqualTo(1);
    for (JsonNode item : filteredByTypeAndPerson.path("items")) {
      assertThat(item.path("eventType").asString()).isEqualTo("ACCESS_DENIED");
      assertThat(item.path("personPseudonym").asString())
          .isEqualTo(expectedPseudonym(deniedPerson.id()));
      assertThat(item.path("actor").asString()).isEqualTo("subject-liste-refus");
      assertThat(item.path("actorFirstName").asString()).isEqualTo("Refuse");
      assertThat(item.path("actorLastName").asString()).isEqualTo("Liste");
      assertThat(item.path("personFirstName").asString()).isEqualTo("Refuse");
      assertThat(item.path("personLastName").asString()).isEqualTo("Liste");
    }

    JsonNode filteredByTypeAndPersonForBootstrap =
        body(
            client
                .get()
                .uri(
                    "/api/v1/audit-log?eventType=FIRST_ADMINISTRATOR_BOOTSTRAPPED&personId="
                        + admin.personId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(filteredByTypeAndPersonForBootstrap.path("totalElements").asLong()).isEqualTo(1);
    JsonNode bootstrapEntry = filteredByTypeAndPersonForBootstrap.path("items").get(0);
    assertThat(bootstrapEntry.path("sequence").asLong()).isEqualTo(bootstrap.sequence());
    assertThat(bootstrapEntry.path("actor").asString()).isEqualTo("system");
    assertThat(bootstrapEntry.path("actorFirstName").isNull()).isTrue();
    assertThat(bootstrapEntry.path("actorLastName").isNull()).isTrue();
    assertThat(bootstrapEntry.path("personFirstName").asString()).isEqualTo("Liste");
    assertThat(bootstrapEntry.path("personLastName").asString()).isEqualTo("Admin");

    Instant from = denial.occurredAt();
    Instant to = from.plusSeconds(1);
    JsonNode filteredByPeriod =
        body(
            client
                .get()
                .uri(
                    "/api/v1/audit-log?personId="
                        + deniedPerson.id()
                        + "&from="
                        + from
                        + "&to="
                        + to)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(filteredByPeriod.path("totalElements").asLong()).isEqualTo(1);
    assertThat(filteredByPeriod.path("items").get(0).path("sequence").asLong())
        .isEqualTo(denial.sequence());

    JsonNode filteredFuture =
        body(
            client
                .get()
                .uri(
                    "/api/v1/audit-log?personId="
                        + deniedPerson.id()
                        + "&from="
                        + Instant.now().plusSeconds(3600))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(filteredFuture.path("totalElements").asLong()).isZero();

    JsonNode paginated =
        body(
            client
                .get()
                .uri("/api/v1/audit-log?page=0&size=1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(paginated.path("items").size()).isEqualTo(1);
    assertThat(paginated.path("totalPages").asInt()).isGreaterThanOrEqualTo(2);

    EntityExchangeResult<String> invalidPeriod =
        client
            .get()
            .uri("/api/v1/audit-log?from=2026-12-22T00:00:00Z&to=2026-12-21T00:00:00Z")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(invalidPeriod).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body(invalidPeriod).path("details").get(0).path("field").asString())
        .isEqualTo("period");
    assertThat(body(invalidPeriod).path("details").get(0).path("code").asString())
        .isEqualTo("INVALID_PERIOD");

    client
        .get()
        .uri("/api/v1/audit-log?page=-1")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .exchange()
        .expectStatus()
        .isBadRequest();
    client
        .get()
        .uri("/api/v1/audit-log?eventType=INCONNU")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .exchange()
        .expectStatus()
        .isBadRequest();
    client
        .get()
        .uri("/api/v1/audit-log?personId=pas-un-uuid")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .exchange()
        .expectStatus()
        .isBadRequest();

    long beforeDeniedAuditQuery = maxSequence();
    client
        .get()
        .uri("/api/v1/audit-log")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-liste-refus"))
        .exchange()
        .expectStatus()
        .isForbidden();
    AuditEntry deniedAuditQuery = singleEntryAfter(beforeDeniedAuditQuery);
    assertThat(deniedAuditQuery.details())
        .containsEntry("reason", "MISSING_PERMISSION")
        .containsEntry("permission", "identity/audit/READ");

    client.get().uri("/api/v1/audit-log").exchange().expectStatus().isUnauthorized();
  }

  @Test
  void searchesAuditLogByActorOrTargetNameFirstNameOrPersonUuid() throws Exception {
    BootstrapAdministratorResult admin =
        bootstrapFirstAdministratorUseCase.bootstrap(
            new BootstrapAdministratorCommand(
                "Admin", "Liste", LocalDate.of(1980, 1, 1), "admin.recherche@example.test", null));
    String adminToken = IDENTITY.tokenFor(admin.subject());
    client
        .get()
        .uri("/api/v1/audit-log?page=0&size=1")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .exchange()
        .expectStatus()
        .isOk();

    Person paul =
        personRepository.save(
            Person.create(
                "Martin", "Paul", LocalDate.of(1990, 4, 4), "paul.recherche@example.test", null));
    userAccountRepository.save(
        UserAccount.create(paul.id(), "subject-recherche", java.util.Set.of(Profile.INTERVENANT))
            .acceptInvitation());
    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-recherche"))
        .exchange()
        .expectStatus()
        .isForbidden();

    List<AuditEntry> entries = auditLogRepository.findAllOrderedBySequence();
    AuditEntry bootstrap =
        entries.stream()
            .filter(entry ->
                entry.eventType() == AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED
                    && expectedPseudonym(admin.personId()).equals(entry.personPseudonym()))
            .reduce((first, second) -> second)
            .orElseThrow();
    AuditEntry denial =
        entries.stream()
            .filter(entry ->
                entry.eventType() == AuditEventType.ACCESS_DENIED
                    && entry.actor().equals("subject-recherche"))
            .reduce((first, second) -> second)
            .orElseThrow();
    AuditEntry invitationAccepted =
        entries.stream()
            .filter(entry ->
                entry.eventType() == AuditEventType.INVITATION_ACCEPTED
                    && entry.actor().equals(admin.subject()))
            .reduce((first, second) -> second)
            .orElseThrow();

    for (String search :
        List.of("Admin", "Liste", "Liste Admin", "Admin Liste", admin.personId().toString())) {
      assertSearchReturns(adminToken, search, invitationAccepted, bootstrap);
    }
    for (String search :
        List.of(
            "Paul",
            "Martin",
            "PAUL",
            "Paul Martin",
            "Martin Paul",
            paul.id().toString(),
            paul.id().toString().toUpperCase())) {
      assertSearchReturns(adminToken, search, denial);
    }
    assertSearchReturns(adminToken, "inconnu");
    assertSearchReturns(
        adminToken,
        "?eventType=FIRST_ADMINISTRATOR_BOOTSTRAPPED&search="
            + URLEncoder.encode("Paul", StandardCharsets.UTF_8));
    assertSearchReturns(
        adminToken,
        "?eventType=ACCESS_DENIED&search=" + URLEncoder.encode("Paul", StandardCharsets.UTF_8),
        denial);
  }

  private void assertSearchReturns(String adminToken, String search, AuditEntry... expected)
      throws Exception {
    String query =
        search.startsWith("?")
            ? search
            : "?search=" + URLEncoder.encode(search, StandardCharsets.UTF_8);
    JsonNode result =
        body(
            client
                .get()
                .uri("/api/v1/audit-log" + query)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());

    List<Long> expectedSequences =
        Arrays.stream(expected)
            .map(AuditEntry::sequence)
            .sorted(Comparator.reverseOrder())
            .toList();
    List<Long> actualSequences = new ArrayList<>();
    for (JsonNode item : result.path("items")) {
      actualSequences.add(item.path("sequence").asLong());
    }
    assertThat(actualSequences)
        .as("search=%s, réponse=%s", search, result)
        .isEqualTo(expectedSequences);
    assertThat(result.path("totalElements").asLong()).isEqualTo(expected.length);
  }

  @Test
  void exposesAuditLogOperationInRuntimeOpenApiDocument() throws Exception {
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
    assertThat(
            document
                .path("paths")
                .path("/api/v1/audit-log")
                .path("get")
                .path("operationId")
                .asString())
        .isEqualTo("listAuditEntries");
    assertThat(document.path("components").path("schemas").has("AuditEntryPageResponse")).isTrue();
    assertThat(
            document
                .path("components")
                .path("schemas")
                .path("AuditEntryResponse")
                .path("properties")
                .has("personPseudonym"))
        .isTrue();
  }

  @Test
  void verificationReportsValidChainAndEntryCount() {
    auditLogRecorder.record(
        new AuditEvent("system", AuditEventType.ACCESS_DENIED, null, Map.of("reason", "DIRECT")));

    AuditChainVerification verification = verifyAuditChainUseCase.verify();

    assertThat(verification.valid()).isTrue();
    assertThat(verification.checkedEntries()).isEqualTo(countAuditEntries());
  }

  @Test
  void accessDeniedAuditEntrySurvivesCallerTransactionRollback() {
    long before = maxSequence();

    new TransactionTemplate(transactionManager)
        .executeWithoutResult(status -> {
          auditLogRecorder.recordAccessDenied(
              new AuditEvent(
                  "subject", AuditEventType.ACCESS_DENIED, null, Map.of("reason", "ROLLED_BACK")));
          status.setRollbackOnly();
        });

    AuditEntry recorded = singleEntryAfter(before);
    assertThat(recorded.details()).containsEntry("reason", "ROLLED_BACK");
  }

  @Test
  void concurrentRecordingsKeepHashChainLinearAndValid() throws Exception {
    ExecutorService executor = Executors.newFixedThreadPool(4);
    try {
      List<Future<?>> futures = new ArrayList<>();
      for (int index = 0; index < 20; index++) {
        String marker = Integer.toString(index);
        futures.add(
            executor.submit(() ->
                auditLogRecorder.record(
                    new AuditEvent(
                        "system",
                        AuditEventType.ACCESS_DENIED,
                        null,
                        Map.of("concurrent", marker)))));
      }
      for (Future<?> future : futures) {
        future.get();
      }
    } finally {
      executor.shutdownNow();
    }

    AuditChainVerification verification = verifyAuditChainUseCase.verify();
    assertThat(verification.valid()).isTrue();
    assertThat(verification.checkedEntries()).isEqualTo(countAuditEntries());
  }

  private boolean hasPrivilege(String privilege) {
    Boolean result =
        jdbcTemplate.queryForObject(
            "select has_table_privilege(current_user, 'audit_logs', ?)", Boolean.class, privilege);
    return Boolean.TRUE.equals(result);
  }

  private long maxSequence() {
    Long value =
        jdbcTemplate.queryForObject(
            "select coalesce(max(sequence), 0) from audit_logs", Long.class);
    return value == null ? 0L : value;
  }

  private long countAuditEntries() {
    Long value = jdbcTemplate.queryForObject("select count(*) from audit_logs", Long.class);
    return value == null ? 0L : value;
  }

  private AuditEntry singleEntryAfter(long sequence) {
    List<AuditEntry> entries =
        auditLogRepository.findAllOrderedBySequence().stream()
            .filter(entry -> entry.sequence() > sequence)
            .toList();
    assertThat(entries).hasSize(1);
    return entries.get(0);
  }

  private static String expectedPseudonym(UUID personId) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(PSEUDONYM_KEY.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of()
          .formatHex(mac.doFinal(personId.toString().getBytes(StandardCharsets.UTF_8)));
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  private static int appliedMigrationsFromHistory() {
    try (Connection connection =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        PreparedStatement statement =
            connection.prepareStatement(
                "select count(*) from flyway_schema_history"
                    + " where version in ('5', '6') and success = true");
        ResultSet resultSet = statement.executeQuery()) {
      resultSet.next();
      return resultSet.getInt(1);
    } catch (SQLException exception) {
      throw new IllegalStateException(exception);
    }
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
