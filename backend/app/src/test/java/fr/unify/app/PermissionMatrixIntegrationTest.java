package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PermissionMatrixIntegrationTest extends SharedIntegrationTest {

  private static final String PSEUDONYM_KEY = "change-me-local-dev";
  private static final String APP_USER = "unify_app";
  private static final String APP_PASSWORD = "unify-app-test-password";
  private static final String ADMIN_SUBJECT = "subject-matrix-admin";
  private static final String INTERVENANT_SUBJECT = "subject-matrix-intervenant";
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final KeycloakAdminStub KEYCLOAK = SharedTestInfrastructure.KEYCLOAK;
  private static final OtlpCaptureServer OTLP = SharedTestInfrastructure.OTLP;

  private static final PostgreSQLContainer<?> POSTGRES = SharedTestInfrastructure.POSTGRES;

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PersonRepository personRepository;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private AuditLogRepository auditLogRepository;

  private final JsonMapper json = JsonMapper.builder().build();
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    SharedTestInfrastructure.resetState();
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    executeAsOwner("delete from permission_matrix_changes");
    jdbcTemplate.update("delete from user_account_profiles");
    jdbcTemplate.update("delete from user_accounts");
    jdbcTemplate.update("delete from persons");
    resetMatrixToSeed();
  }

  @Test
  void migratesMatrixHistorySchemaAndSeededPermissions() {
    Integer appliedMigrations = appliedMigrationsFromHistory();
    List<String> columns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'permission_matrix_changes'
            order by ordinal_position
            """,
            String.class);
    List<Map<String, Object>> seeded =
        jdbcTemplate.queryForList(
            """
            select profile, module, feature, action from profile_permissions
            where module = 'identity' and feature = 'permission-matrix'
            order by action
            """);

    assertThat(appliedMigrations).isEqualTo(2);
    assertThat(hasTablePrivilege("permission_matrix_changes", "SELECT")).isTrue();
    assertThat(hasTablePrivilege("permission_matrix_changes", "INSERT")).isTrue();
    assertThat(hasTablePrivilege("permission_matrix_changes", "UPDATE")).isFalse();
    assertThat(hasTablePrivilege("permission_matrix_changes", "DELETE")).isFalse();
    assertThat(hasTablePrivilege("permission_matrix_changes", "TRUNCATE")).isFalse();
    assertThatThrownBy(() ->
            jdbcTemplate.update(
                "update permission_matrix_changes set actor = 'intrus' where sequence = -1"))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("permission denied");
    assertThatThrownBy(
            () -> jdbcTemplate.update("delete from permission_matrix_changes where sequence = -1"))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("permission denied");
    assertThat(columns)
        .containsExactly(
            "id",
            "sequence",
            "occurred_at",
            "actor",
            "person_pseudonym",
            "profile",
            "module",
            "feature",
            "action",
            "granted_before",
            "granted_after");
    assertThat(seeded)
        .hasSize(2)
        .allSatisfy(row -> assertThat(row.get("profile")).isEqualTo("ADMINISTRATEUR"));
    assertThat(seeded).extracting(row -> row.get("action")).containsExactly("READ", "UPDATE");
  }

  @Test
  void administratorConsultsMatrixCatalogAndEffectivePermissions() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.matrix@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);

    EntityExchangeResult<String> matrixResponse =
        client
            .get()
            .uri("/api/v1/permission-matrix")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode matrix = body(matrixResponse);
    assertThat(matrix.path("profiles").size()).isEqualTo(5);
    assertThat(matrix.path("profiles").get(0).path("profile").asString())
        .isEqualTo("ADMINISTRATEUR");
    assertThat(matrix.path("profiles").get(0).path("permissions").size()).isEqualTo(17);
    assertThat(matrix.path("profiles").get(0).path("effectivePermissions").size()).isEqualTo(17);
    for (JsonNode profile : matrix.path("profiles")) {
      if (!profile.path("profile").asString().equals("ADMINISTRATEUR")) {
        assertThat(profile.path("permissions").size()).isZero();
        assertThat(profile.path("effectivePermissions").size()).isZero();
      }
    }
    JsonNode catalog = matrix.path("catalog");
    assertThat(catalog.size()).isEqualTo(17);
    assertThat(catalog.toString())
        .contains(
            "{\"module\":\"identity\",\"feature\":\"account\",\"action\":\"READ\",\"removable\":false}")
        .contains(
            "{\"module\":\"identity\",\"feature\":\"profile\",\"action\":\"READ\",\"removable\":false}")
        .contains(
            "{\"module\":\"identity\",\"feature\":\"profile\",\"action\":\"CREATE\",\"removable\":false}")
        .contains(
            "{\"module\":\"identity\",\"feature\":\"profile\",\"action\":\"UPDATE\",\"removable\":false}")
        .contains(
            "{\"module\":\"identity\",\"feature\":\"profile\",\"action\":\"DELETE\",\"removable\":false}")
        .contains(
            "{\"module\":\"identity\",\"feature\":\"permission-matrix\",\"action\":\"UPDATE\",\"removable\":false}")
        .contains(
            "{\"module\":\"identity\",\"feature\":\"design-system\",\"action\":\"READ\",\"removable\":true}")
        .contains(
            "{\"module\":\"identity\",\"feature\":\"design-system\",\"action\":\"UPDATE\",\"removable\":true}")
        .contains(
            "{\"module\":\"person\",\"feature\":\"person\",\"action\":\"READ\",\"removable\":true}")
        .contains(
            "{\"module\":\"person\",\"feature\":\"person\",\"action\":\"UPDATE\",\"removable\":true}");

    JsonNode effective =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix/profiles/ADMINISTRATEUR/effective-permissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(effective.path("profile").asString()).isEqualTo("ADMINISTRATEUR");
    assertThat(effective.path("effectivePermissions").size()).isEqualTo(17);

    JsonNode emptyEffective =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix/profiles/ELEVE_ADHERENT/effective-permissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(emptyEffective.path("effectivePermissions").size()).isZero();
  }

  @Test
  void grantRevokeIsHistorizedAuditedAndEffectiveOnNextCalls() {
    UUID adminPersonId =
        createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.matrix@example.test");
    createAccount(Profile.INTERVENANT, INTERVENANT_SUBJECT, "intervenant.matrix@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String intervenantToken = IDENTITY.tokenFor(INTERVENANT_SUBJECT);

    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isForbidden();

    long beforeGrant = maxAuditSequence();
    EntityExchangeResult<String> granted =
        client
            .post()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"module": "person", "feature": "person", "action": "READ"}
                """)
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();
    JsonNode grantedBody = body(granted);
    assertThat(grantedBody.path("profile").asString()).isEqualTo("INTERVENANT");
    assertThat(grantedBody.path("permissions").toString())
        .isEqualTo(
            "[{\"module\":\"person\",\"feature\":\"person\",\"action\":\"READ\",\"removable\":true}]");
    assertThat(grantedBody.path("effectivePermissions").toString())
        .isEqualTo(grantedBody.path("permissions").toString());

    Map<String, Object> changeRow =
        jdbcTemplate.queryForMap(
            """
            select actor, person_pseudonym, profile, module, feature, action,
                   granted_before, granted_after
            from permission_matrix_changes
            """);
    assertThat(changeRow.get("actor")).isEqualTo(ADMIN_SUBJECT);
    assertThat(changeRow.get("person_pseudonym")).isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(changeRow.get("profile")).isEqualTo("INTERVENANT");
    assertThat(changeRow.get("module")).isEqualTo("person");
    assertThat(changeRow.get("feature")).isEqualTo("person");
    assertThat(changeRow.get("action")).isEqualTo("READ");
    assertThat(changeRow.get("granted_before")).isEqualTo(false);
    assertThat(changeRow.get("granted_after")).isEqualTo(true);

    AuditEntry grantAudit = singleEntryAfter(beforeGrant);
    assertThat(grantAudit.eventType()).isEqualTo(AuditEventType.PERMISSION_MATRIX_UPDATED);
    assertThat(grantAudit.actor()).isEqualTo(ADMIN_SUBJECT);
    assertThat(grantAudit.personPseudonym()).isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(grantAudit.details())
        .containsEntry("profile", "INTERVENANT")
        .containsEntry("permission", "person/person/READ")
        .containsEntry("change", "GRANTED")
        .containsEntry("before", "false")
        .containsEntry("after", "true");
    assertThat(grantAudit.hash()).isEqualTo(grantAudit.recalculateHash());

    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isOk();

    JsonNode historyAfterGrant =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix/history")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(historyAfterGrant.path("totalElements").asLong()).isEqualTo(1);
    JsonNode firstChange = historyAfterGrant.path("items").get(0);
    assertThat(firstChange.path("actor").asString()).isEqualTo(ADMIN_SUBJECT);
    assertThat(firstChange.path("actorFirstName").asString()).isEqualTo("Test");
    assertThat(firstChange.path("actorLastName").asString()).isEqualTo("Matrix");
    assertThat(firstChange.path("personPseudonym").asString())
        .isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(firstChange.path("profile").asString()).isEqualTo("INTERVENANT");
    assertThat(firstChange.path("permission").path("module").asString()).isEqualTo("person");
    assertThat(firstChange.path("permission").path("feature").asString()).isEqualTo("person");
    assertThat(firstChange.path("permission").path("action").asString()).isEqualTo("READ");
    assertThat(firstChange.path("permission").path("removable").asBoolean()).isTrue();
    assertThat(firstChange.path("grantedBefore").asBoolean()).isFalse();
    assertThat(firstChange.path("grantedAfter").asBoolean()).isTrue();
    assertThat(firstChange.path("occurredAt").asString()).isNotBlank();

    long beforeRevoke = maxAuditSequence();
    JsonNode revoked =
        body(
            client
                .delete()
                .uri(
                    "/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/READ")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(revoked.path("permissions").size()).isZero();
    AuditEntry revokeAudit = singleEntryAfter(beforeRevoke);
    assertThat(revokeAudit.eventType()).isEqualTo(AuditEventType.PERMISSION_MATRIX_UPDATED);
    assertThat(revokeAudit.details())
        .containsEntry("change", "REVOKED")
        .containsEntry("before", "true")
        .containsEntry("after", "false");

    client
        .get()
        .uri("/api/v1/persons")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isForbidden();

    JsonNode historyAfterRevoke =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix/history?page=0&size=20")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(historyAfterRevoke.path("totalElements").asLong()).isEqualTo(2);
    JsonNode newest = historyAfterRevoke.path("items").get(0);
    assertThat(newest.path("sequence").asLong()).isEqualTo(2);
    assertThat(newest.path("actorFirstName").asString()).isEqualTo("Test");
    assertThat(newest.path("actorLastName").asString()).isEqualTo("Matrix");
    assertThat(newest.path("grantedBefore").asBoolean()).isTrue();
    assertThat(newest.path("grantedAfter").asBoolean()).isFalse();
  }

  @Test
  void refusesUnknownProtectedAndConflictingChangesWithoutHistoryOrAudit() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.matrix@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long before = maxAuditSequence();

    EntityExchangeResult<String> unknown =
        client
            .post()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"module": "person", "feature": "person", "action": "VALIDATE"}
                """)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode unknownBody = body(unknown);
    assertThat(unknownBody.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(unknownBody.path("details").get(0).path("field").asString()).isEqualTo("permission");
    assertThat(unknownBody.path("details").get(0).path("code").asString())
        .isEqualTo("UNKNOWN_PERMISSION");

    EntityExchangeResult<String> protectedAttempt =
        client
            .delete()
            .uri(
                "/api/v1/permission-matrix/profiles/ADMINISTRATEUR/permissions/identity/account/READ")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(protectedAttempt).path("code").asString()).isEqualTo("PROTECTED_PERMISSION");

    EntityExchangeResult<String> notGranted =
        client
            .delete()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/READ")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(notGranted).path("code").asString()).isEqualTo("PERMISSION_NOT_GRANTED");

    EntityExchangeResult<String> alreadyGranted =
        client
            .post()
            .uri("/api/v1/permission-matrix/profiles/ADMINISTRATEUR/permissions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"module": "person", "feature": "person", "action": "READ"}
                """)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(alreadyGranted).path("code").asString())
        .isEqualTo("PERMISSION_ALREADY_GRANTED");

    EntityExchangeResult<String> invalidAction =
        client
            .post()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"module": "person", "feature": "person", "action": "INCONNU"}
                """)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(invalidAction).path("code").asString()).isEqualTo("INVALID_REQUEST");

    EntityExchangeResult<String> unknownProfile =
        client
            .delete()
            .uri("/api/v1/permission-matrix/profiles/INCONNU/permissions/person/person/READ")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknownProfile).path("code").asString()).isEqualTo("PROFILE_NOT_FOUND");

    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from permission_matrix_changes", Integer.class))
        .isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from profile_permissions where profile = 'INTERVENANT'",
                Integer.class))
        .isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from profile_permissions where profile = 'ADMINISTRATEUR'",
                Integer.class))
        .isEqualTo(17);
    assertThat(auditLogRepository.findAllOrderedBySequence())
        .filteredOn(entry -> entry.sequence() > before)
        .noneMatch(entry -> entry.eventType() == AuditEventType.PERMISSION_MATRIX_UPDATED);
  }

  @Test
  void allowsGrantingAndRevokingNonProtectedDesignSystemPermissions() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.matrix@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);

    JsonNode granted =
        body(
            client
                .post()
                .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {"module": "identity", "feature": "design-system", "action": "READ"}
                    """)
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody(String.class)
                .returnResult());
    assertThat(granted.path("permissions").toString())
        .isEqualTo(
            "[{\"module\":\"identity\",\"feature\":\"design-system\",\"action\":\"READ\",\"removable\":true}]");

    JsonNode revoked =
        body(
            client
                .delete()
                .uri(
                    "/api/v1/permission-matrix/profiles/INTERVENANT/permissions/identity/design-system/READ")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(revoked.path("permissions").size()).isZero();
    assertThat(
            auditLogRepository.findAllOrderedBySequence().stream()
                .filter(entry -> entry.eventType() == AuditEventType.PERMISSION_MATRIX_UPDATED)
                .count())
        .isEqualTo(2);
  }

  @Test
  void deniesUnauthenticatedAndNonAdministratorOnMatrixEndpoints() {
    createAccount(Profile.INTERVENANT, INTERVENANT_SUBJECT, "intervenant.matrix@example.test");
    String intervenantToken = IDENTITY.tokenFor(INTERVENANT_SUBJECT);
    long before = maxAuditSequence();

    client.get().uri("/api/v1/permission-matrix").exchange().expectStatus().isUnauthorized();
    client
        .get()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/effective-permissions")
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client
        .post()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"module": "person", "feature": "person", "action": "READ"}
            """)
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client
        .delete()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/READ")
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client
        .get()
        .uri("/api/v1/permission-matrix/history")
        .exchange()
        .expectStatus()
        .isUnauthorized();

    EntityExchangeResult<String> matrixDenied =
        client
            .get()
            .uri("/api/v1/permission-matrix")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(matrixDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");
    client
        .get()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/effective-permissions")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .post()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"module": "person", "feature": "person", "action": "READ"}
            """)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .delete()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/READ")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .get()
        .uri("/api/v1/permission-matrix/history")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isForbidden();

    List<AuditEntry> newEntries =
        auditLogRepository.findAllOrderedBySequence().stream()
            .filter(entry -> entry.sequence() > before)
            .toList();
    assertThat(newEntries).hasSize(5);
    assertThat(newEntries)
        .allSatisfy(entry -> {
          assertThat(entry.eventType()).isEqualTo(AuditEventType.ACCESS_DENIED);
          assertThat(entry.actor()).isEqualTo(INTERVENANT_SUBJECT);
          assertThat(entry.details()).containsEntry("reason", "MISSING_PERMISSION");
        });
    assertThat(newEntries)
        .extracting(entry -> entry.details().get("permission"))
        .containsExactly(
            "identity/permission-matrix/READ",
            "identity/permission-matrix/READ",
            "identity/permission-matrix/UPDATE",
            "identity/permission-matrix/UPDATE",
            "identity/permission-matrix/READ");
  }

  @Test
  void exposesPermissionMatrixOperationsInRuntimeOpenApiDocument() {
    JsonNode document =
        body(
            client
                .get()
                .uri("/v3/api-docs")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(
            document
                .path("paths")
                .path("/api/v1/permission-matrix")
                .path("get")
                .path("operationId")
                .asString())
        .isEqualTo("getPermissionMatrix");
    assertThat(
            document
                .path("paths")
                .path("/api/v1/permission-matrix/profiles/{profile}/effective-permissions")
                .path("get")
                .path("operationId")
                .asString())
        .isEqualTo("getProfileEffectivePermissions");
    assertThat(
            document
                .path("paths")
                .path("/api/v1/permission-matrix/profiles/{profile}/permissions")
                .path("post")
                .path("operationId")
                .asString())
        .isEqualTo("grantProfilePermission");
    assertThat(
            document
                .path("paths")
                .path(
                    "/api/v1/permission-matrix/profiles/{profile}/permissions/{module}/{feature}/{action}")
                .path("delete")
                .path("operationId")
                .asString())
        .isEqualTo("revokeProfilePermission");
    assertThat(
            document
                .path("paths")
                .path("/api/v1/permission-matrix/history")
                .path("get")
                .path("operationId")
                .asString())
        .isEqualTo("listPermissionMatrixChanges");
    assertThat(document.path("components").path("schemas").has("PermissionMatrixResponse"))
        .isTrue();
    assertThat(document.path("components").path("schemas").has("PermissionResponse")).isTrue();
    assertThat(
            document
                .path("components")
                .path("schemas")
                .path("PermissionResponse")
                .path("properties")
                .has("removable"))
        .isTrue();
  }

  private UUID createAccount(String profile, String subject, String email) {
    Person person =
        personRepository.save(
            Person.create("Matrix", "Test", LocalDate.of(1990, 1, 1), email, null));
    userAccountRepository.save(
        UserAccount.create(person.id(), subject, Set.of(profile)).acceptInvitation());
    return person.id();
  }

  private void resetMatrixToSeed() {
    jdbcTemplate.update("delete from profile_permissions");
    List<String[]> seed =
        List.of(
            new String[] {"identity", "account", "READ"},
            new String[] {"identity", "account", "CREATE"},
            new String[] {"identity", "account", "UPDATE"},
            new String[] {"identity", "account", "DELETE"},
            new String[] {"identity", "profile", "READ"},
            new String[] {"identity", "profile", "CREATE"},
            new String[] {"identity", "profile", "UPDATE"},
            new String[] {"identity", "profile", "DELETE"},
            new String[] {"identity", "audit", "READ"},
            new String[] {"identity", "permission-matrix", "READ"},
            new String[] {"identity", "permission-matrix", "UPDATE"},
            new String[] {"identity", "design-system", "READ"},
            new String[] {"identity", "design-system", "UPDATE"},
            new String[] {"person", "person", "READ"},
            new String[] {"person", "person", "CREATE"},
            new String[] {"person", "person", "UPDATE"},
            new String[] {"person", "person", "DELETE"});
    for (String[] permission : seed) {
      jdbcTemplate.update(
          "insert into profile_permissions (profile, module, feature, action) values (?, ?, ?, ?)",
          "ADMINISTRATEUR",
          permission[0],
          permission[1],
          permission[2]);
    }
  }

  private long maxAuditSequence() {
    Long value =
        jdbcTemplate.queryForObject(
            "select coalesce(max(sequence), 0) from audit_logs", Long.class);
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

  private static Integer appliedMigrationsFromHistory() {
    try (Connection connection =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        PreparedStatement statement =
            connection.prepareStatement(
                "select count(*) from flyway_schema_history"
                    + " where version in ('7', '8') and success = true");
        ResultSet resultSet = statement.executeQuery()) {
      resultSet.next();
      return resultSet.getInt(1);
    } catch (SQLException exception) {
      throw new IllegalStateException(exception);
    }
  }

  private static void executeAsOwner(String sql) {
    try (Connection connection =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.executeUpdate();
    } catch (SQLException exception) {
      throw new IllegalStateException(exception);
    }
  }

  private boolean hasTablePrivilege(String table, String privilege) {
    Boolean result =
        jdbcTemplate.queryForObject(
            "select has_table_privilege(current_user, ?, ?)", Boolean.class, table, privilege);
    return Boolean.TRUE.equals(result);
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

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
