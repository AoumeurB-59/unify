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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DesignSystemThemeIntegrationTest extends SharedIntegrationTest {

  private static final String PSEUDONYM_KEY = SharedTestInfrastructure.PSEUDONYM_KEY;
  private static final String ADMIN_SUBJECT = "subject-theme-admin";
  private static final String NON_ADMIN_SUBJECT = "subject-theme-non-admin";
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;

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
    removeImportedThemes();
  }

  @AfterEach
  void removeImportedThemes() {
    jdbcTemplate.update("delete from design_system_themes where built_in = false");
  }

  @Test
  void migratesThemesTableConstraintsIndexesSeedPermissionsAndAuditEvents() {
    Integer migration =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '18' and success = true",
            Integer.class);
    List<String> columns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'design_system_themes'
            order by ordinal_position
            """,
            String.class);
    List<String> constraints =
        jdbcTemplate.queryForList(
            """
            select conname from pg_constraint
            where conrelid = 'design_system_themes'::regclass
            order by conname
            """,
            String.class);
    Map<String, String> indexes =
        jdbcTemplate
            .query(
                """
                select indexname, indexdef from pg_indexes
                where schemaname = 'public' and tablename = 'design_system_themes'
                """,
                (resultSet, rowNumber) ->
                    Map.entry(resultSet.getString("indexname"), resultSet.getString("indexdef")))
            .stream()
            .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    List<Map<String, Object>> seeded =
        jdbcTemplate.queryForList(
            """
            select key, label, built_in, is_default, config::text as config
            from design_system_themes
            order by key
            """);
    List<Map<String, Object>> designSystemPermissions =
        jdbcTemplate.queryForList(
            """
            select profile, module, feature, action from profile_permissions
            where module = 'identity' and feature = 'design-system'
            order by action
            """);
    Integer permissionCount =
        jdbcTemplate.queryForObject("select count(*) from profile_permissions", Integer.class);
    String auditConstraint =
        jdbcTemplate.queryForObject(
            """
            select pg_get_constraintdef(c.oid)
            from pg_constraint c join pg_class t on t.oid = c.conrelid
            where t.relname = 'audit_logs' and c.conname = 'ck_audit_logs_event_type'
            """,
            String.class);

    assertThat(migration).isEqualTo(1);
    assertThat(columns)
        .containsExactly("key", "label", "built_in", "is_default", "config", "created_at");
    assertThat(constraints)
        .contains(
            "pk_design_system_themes",
            "ck_design_system_themes_key_format",
            "ck_design_system_themes_label_not_blank",
            "ck_design_system_themes_config_object");
    assertThat(indexes)
        .containsKeys(
            "uq_design_system_themes_label_lower", "uq_design_system_themes_single_default");
    assertThat(indexes.get("uq_design_system_themes_label_lower")).contains("lower");
    assertThat(indexes.get("uq_design_system_themes_single_default")).contains("WHERE is_default");
    assertThat(hasTablePrivilege("design_system_themes", "SELECT")).isTrue();
    assertThat(hasTablePrivilege("design_system_themes", "INSERT")).isTrue();
    assertThat(hasTablePrivilege("design_system_themes", "UPDATE")).isTrue();
    assertThat(hasTablePrivilege("design_system_themes", "DELETE")).isTrue();

    assertThat(seeded)
        .extracting(row -> row.get("key"))
        .containsExactly("amethyste", "foret", "ocean", "papier-encre");
    Map<String, Map<String, Object>> seededByKey =
        seeded.stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    row -> String.valueOf(row.get("key")), row -> row));
    assertThat(seededByKey.get("papier-encre").get("label")).isEqualTo("Papier & Encre");
    assertThat(seededByKey.get("papier-encre").get("built_in")).isEqualTo(true);
    assertThat(seededByKey.get("papier-encre").get("is_default")).isEqualTo(true);
    assertThat(seededByKey.get("papier-encre").get("config")).isEqualTo("{}");
    for (String key : List.of("ocean", "foret", "amethyste")) {
      assertThat(seededByKey.get(key).get("built_in")).isEqualTo(true);
      assertThat(seededByKey.get(key).get("is_default")).isEqualTo(false);
    }
    JsonNode ocean = json.readTree(String.valueOf(seededByKey.get("ocean").get("config")));
    assertThat(ocean.path("schemaVersion").asInt()).isEqualTo(1);
    assertThat(ocean.path("shape").path("radius").asDouble()).isEqualTo(0.5);
    assertThat(ocean.path("light").path("brand").path("primary").asString()).isEqualTo("#0B6E99");
    assertThat(ocean.path("typography").path("arabic").asString()).isEqualTo("cairo");
    JsonNode foret = json.readTree(String.valueOf(seededByKey.get("foret").get("config")));
    assertThat(foret.path("light").path("brand").path("primary").asString()).isEqualTo("#166534");
    assertThat(foret.path("typography").path("arabic").asString()).isEqualTo("noto-sans-arabic");
    JsonNode amethyste = json.readTree(String.valueOf(seededByKey.get("amethyste").get("config")));
    assertThat(amethyste.path("light").path("brand").path("primary").asString())
        .isEqualTo("#6D28D9");
    assertThat(amethyste.path("typography").path("baseSize").asInt()).isEqualTo(17);

    assertThat(permissionCount).isEqualTo(13);
    assertThat(designSystemPermissions)
        .hasSize(2)
        .allSatisfy(row -> {
          assertThat(row.get("profile")).isEqualTo("ADMINISTRATEUR");
          assertThat(row.get("module")).isEqualTo("identity");
          assertThat(row.get("feature")).isEqualTo("design-system");
        });
    assertThat(designSystemPermissions)
        .extracting(row -> row.get("action"))
        .containsExactly("READ", "UPDATE");
    assertThat(auditConstraint)
        .contains(
            "DESIGN_SYSTEM_THEME_IMPORTED",
            "DESIGN_SYSTEM_THEME_DELETED",
            "DESIGN_SYSTEM_DEFAULT_THEME_CHANGED");
  }

  @Test
  void enforcesTableConstraintsForFormatLabelConfigAndSingleDefault() {
    assertThatThrownBy(() ->
            jdbcTemplate.update(
                """
                insert into design_system_themes (key, label, built_in, is_default, config)
                values ('Papier', 'Libellé', false, false, '{}'::jsonb)
                """))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() ->
            jdbcTemplate.update(
                """
                insert into design_system_themes (key, label, built_in, is_default, config)
                values ('nouveau', '   ', false, false, '{}'::jsonb)
                """))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() ->
            jdbcTemplate.update(
                """
                insert into design_system_themes (key, label, built_in, is_default, config)
                values ('nouveau', 'Nouveau', false, false, '[]'::jsonb)
                """))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() ->
            jdbcTemplate.update(
                """
                insert into design_system_themes (key, label, built_in, is_default, config)
                values ('nouveau', 'OCÉAN', false, false, '{}'::jsonb)
                """))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() ->
            jdbcTemplate.update(
                """
                insert into design_system_themes (key, label, built_in, is_default, config)
                values ('nouveau', 'Nouveau', false, true, '{}'::jsonb)
                """))
        .isInstanceOf(DataAccessException.class);
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from design_system_themes where key = 'nouveau'", Integer.class))
        .isZero();
  }

  @Test
  void servesThePublicCatalogWithoutTokenWithValidatedBuiltInThemes() {
    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/design-system/catalog")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    assertThat(response.getResponseHeaders().getFirst("Content-Type")).contains("application/json");
    JsonNode body = json.readTree(response.getResponseBody());
    assertThat(body.path("defaultThemeKey").asString()).isEqualTo("papier-encre");
    JsonNode themes = body.path("themes");
    assertThat(themes.size()).isEqualTo(4);
    assertThat(fieldValues(themes, "key"))
        .containsExactly("amethyste", "foret", "ocean", "papier-encre");
    assertThat(fieldValues(themes, "label"))
        .containsExactly("Améthyste", "Forêt", "Océan", "Papier & Encre");
    for (JsonNode theme : themes) {
      assertThat(theme.path("builtIn").asBoolean()).isTrue();
      assertThat(theme.path("config").isObject()).isTrue();
    }
    assertThat(themes.get(0).path("config").path("light").path("brand").path("primary").asString())
        .isEqualTo("#6D28D9");
    assertThat(themes.get(1).path("config").path("shape").path("radius").asDouble()).isEqualTo(1.0);
    assertThat(themes.get(2).path("config").path("light").path("brand").path("primary").asString())
        .isEqualTo("#0B6E99");
    assertThat(themes.get(3).path("isDefault").asBoolean()).isTrue();
    assertThat(themes.get(3).path("config").isObject()).isTrue();
    assertThat(themes.get(3).path("config").size()).isZero();
    assertThat(themes.get(0).path("isDefault").asBoolean()).isFalse();
  }

  @Test
  void servesImportedThemesAfterBuiltInThemesInThePublicCatalog() {
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values ('00000000-0000-7000-8000-000000000010', 'Aaa importé', false, false, ?::jsonb)
        """,
        """
        {"schemaVersion": 1, "shape": {"radius": 1}}
        """);

    JsonNode body =
        body(
            client
                .get()
                .uri("/api/v1/design-system/catalog")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());

    assertThat(body.path("defaultThemeKey").asString()).isEqualTo("papier-encre");
    JsonNode themes = body.path("themes");
    assertThat(themes.size()).isEqualTo(5);
    assertThat(fieldValues(themes, "key"))
        .containsExactly(
            "amethyste", "foret", "ocean", "papier-encre", "00000000-0000-7000-8000-000000000010");
    JsonNode imported = themes.get(4);
    assertThat(imported.path("label").asString()).isEqualTo("Aaa importé");
    assertThat(imported.path("builtIn").asBoolean()).isFalse();
    assertThat(imported.path("isDefault").asBoolean()).isFalse();
    assertThat(imported.path("config").path("shape").path("radius").asDouble()).isEqualTo(1.0);
  }

  @Test
  void exposesThePublicCatalogOperationInTheRuntimeOpenApiDocument() {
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
                .path("/api/v1/design-system/catalog")
                .path("get")
                .path("operationId")
                .asString())
        .isEqualTo("getDesignSystemCatalog");
    assertThat(document.path("components").path("schemas").has("DesignSystemCatalogResponse"))
        .isTrue();
    assertThat(document.path("components").path("schemas").has("DesignSystemThemeResponse"))
        .isTrue();
  }

  private boolean hasTablePrivilege(String table, String privilege) {
    Boolean result =
        jdbcTemplate.queryForObject(
            "select has_table_privilege(current_user, ?, ?)", Boolean.class, table, privilege);
    return Boolean.TRUE.equals(result);
  }

  @Test
  void listsThemesForAdministrationWithReadPermission() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.theme@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/design-system/themes")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.isArray()).isTrue();
    assertThat(body.size()).isEqualTo(4);
    assertThat(fieldValues(body, "key"))
        .containsExactly("amethyste", "foret", "ocean", "papier-encre");
    assertThat(fieldValues(body, "label"))
        .containsExactly("Améthyste", "Forêt", "Océan", "Papier & Encre");
    for (JsonNode theme : body) {
      assertThat(theme.path("builtIn").asBoolean()).isTrue();
      assertThat(theme.path("config").isObject()).isTrue();
    }
    assertThat(body.get(3).path("isDefault").asBoolean()).isTrue();
  }

  @Test
  void deniesThemeAdministrationWithoutTokenOrPermissionAndAuditsRefusal() {
    UUID nonAdminPersonId =
        createAccount(Profile.ELEVE_ADHERENT, NON_ADMIN_SUBJECT, "eleve.theme@example.test");
    String token = IDENTITY.tokenFor(NON_ADMIN_SUBJECT);

    client.get().uri("/api/v1/design-system/themes").exchange().expectStatus().isUnauthorized();
    client
        .post()
        .uri("/api/v1/design-system/themes")
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"label\":\"Sans jeton\",\"config\":{}}")
        .exchange()
        .expectStatus()
        .isUnauthorized();

    long before = maxAuditSequence();
    EntityExchangeResult<String> listDenied =
        client
            .get()
            .uri("/api/v1/design-system/themes")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(listDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    EntityExchangeResult<String> importDenied =
        client
            .post()
            .uri("/api/v1/design-system/themes")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"label\":\"\",\"config\":[]}")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(importDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    EntityExchangeResult<String> wrongContentTypeDenied =
        client
            .post()
            .uri("/api/v1/design-system/themes")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.TEXT_PLAIN)
            .body("corps invalide")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(wrongContentTypeDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    List<AuditEntry> deniedEntries = entriesAfter(before);
    assertThat(deniedEntries).hasSize(3);
    assertThat(deniedEntries)
        .allSatisfy(entry -> {
          assertThat(entry.eventType()).isEqualTo(AuditEventType.ACCESS_DENIED);
          assertThat(entry.actor()).isEqualTo(NON_ADMIN_SUBJECT);
          assertThat(entry.personPseudonym()).isEqualTo(expectedPseudonym(nonAdminPersonId));
          assertThat(entry.details()).containsEntry("reason", "MISSING_PERMISSION");
        });
    assertThat(deniedEntries)
        .extracting(entry -> entry.details().get("permission"))
        .containsExactly(
            "identity/design-system/READ",
            "identity/design-system/UPDATE",
            "identity/design-system/UPDATE");
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from design_system_themes where built_in = false", Integer.class))
        .isZero();
  }

  @Test
  void importsAValidThemeStoresJsonbAndAuditsIt() {
    UUID adminPersonId =
        createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.theme@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long before = maxAuditSequence();

    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/design-system/themes")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "label": "  Thème Perso  ",
                  "config": {"schemaVersion": 1, "shape": {"radius": 1}}
                }
                """)
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();

    JsonNode created = body(response);
    String key = created.path("key").asString();
    assertThat(key).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    assertThat(created.path("label").asString()).isEqualTo("Thème Perso");
    assertThat(created.path("builtIn").asBoolean()).isFalse();
    assertThat(created.path("isDefault").asBoolean()).isFalse();
    assertThat(created.path("config").path("schemaVersion").asInt()).isEqualTo(1);
    assertThat(created.path("config").path("shape").path("radius").asDouble()).isEqualTo(1.0);

    Map<String, Object> row =
        jdbcTemplate.queryForMap(
            """
            select label, built_in, is_default, config::text as config, jsonb_typeof(config) as type
            from design_system_themes where key = ?
            """,
            key);
    assertThat(row.get("label")).isEqualTo("Thème Perso");
    assertThat(row.get("built_in")).isEqualTo(false);
    assertThat(row.get("is_default")).isEqualTo(false);
    assertThat(row.get("type")).isEqualTo("object");
    assertThat(String.valueOf(row.get("config"))).contains("\"radius\": 1");

    AuditEntry audit = singleEntryAfter(before);
    assertThat(audit.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_THEME_IMPORTED);
    assertThat(audit.actor()).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.personPseudonym()).isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(audit.details())
        .containsEntry("themeKey", key)
        .containsEntry("label", "Thème Perso");
    assertThat(audit.hash()).isEqualTo(audit.recalculateHash());

    JsonNode adminList =
        body(
            client
                .get()
                .uri("/api/v1/design-system/themes")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(adminList.size()).isEqualTo(5);
    JsonNode imported = adminList.get(4);
    assertThat(imported.path("key").asString()).isEqualTo(key);
    assertThat(imported.path("label").asString()).isEqualTo("Thème Perso");
    assertThat(imported.path("builtIn").asBoolean()).isFalse();

    JsonNode publicCatalog =
        body(
            client
                .get()
                .uri("/api/v1/design-system/catalog")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(publicCatalog.path("themes").size()).isEqualTo(5);
  }

  @Test
  void rollsBackThemeImportWhenAuditWriteFailsInTheSameTransaction() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.theme@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE OR REPLACE FUNCTION fail_design_system_theme_audit() RETURNS trigger AS $$
        BEGIN
          IF NEW.event_type = 'DESIGN_SYSTEM_THEME_IMPORTED' THEN
            RAISE EXCEPTION 'audit indisponible';
          END IF;
          RETURN NEW;
        END;
        $$ LANGUAGE plpgsql
        """);
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE TRIGGER trg_fail_design_system_theme_audit
        BEFORE INSERT ON audit_logs
        FOR EACH ROW EXECUTE FUNCTION fail_design_system_theme_audit()
        """);
    try {
      client
          .post()
          .uri("/api/v1/design-system/themes")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .contentType(MediaType.APPLICATION_JSON)
          .body("{\"label\":\"Audit bloqué\",\"config\":{\"schemaVersion\":1}}")
          .exchange()
          .expectStatus()
          .is5xxServerError();
    } finally {
      SharedTestInfrastructure.executeAsOwner(
          "DROP TRIGGER IF EXISTS trg_fail_design_system_theme_audit ON audit_logs");
      SharedTestInfrastructure.executeAsOwner(
          "DROP FUNCTION IF EXISTS fail_design_system_theme_audit()");
    }

    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from design_system_themes where label = 'Audit bloqué'",
                Integer.class))
        .isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where event_type = 'DESIGN_SYSTEM_THEME_IMPORTED'",
                Integer.class))
        .isZero();
  }

  @Test
  void rejectsInvalidImportEnvelopesWithStableValidationCodes() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.theme@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long before = maxAuditSequence();
    String tooLongConfig =
        "{\"label\":\"Trop long\",\"config\":{\"padding\":\"" + "x".repeat(65_536) + "\"}}";

    assertValidationError(token, "{}", "label", "REQUIRED");
    assertValidationError(token, "{\"label\":\"   \",\"config\":{}}", "label", "REQUIRED");
    assertValidationError(
        token, "{\"label\":\"" + "a".repeat(101) + "\",\"config\":{}}", "label", "TOO_LONG");
    assertValidationError(token, "{\"label\":\"Sans config\"}", "config", "INVALID_THEME_CONFIG");
    assertValidationError(
        token, "{\"label\":\"Config nulle\",\"config\":null}", "config", "INVALID_THEME_CONFIG");
    assertValidationError(
        token, "{\"label\":\"Tableau\",\"config\":[]}", "config", "INVALID_THEME_CONFIG");
    assertValidationError(
        token,
        "{\"label\":\"Version\",\"config\":{\"schemaVersion\":2}}",
        "config",
        "UNSUPPORTED_SCHEMA_VERSION");
    assertValidationError(
        token,
        "{\"label\":\"Version texte\",\"config\":{\"schemaVersion\":\"1\"}}",
        "config",
        "UNSUPPORTED_SCHEMA_VERSION");
    assertValidationError(
        token,
        "{\"label\":\"Version énorme\",\"config\":{\"schemaVersion\":99999999999999999999}}",
        "config",
        "UNSUPPORTED_SCHEMA_VERSION");
    assertValidationError(token, tooLongConfig, "config", "TOO_LONG");
    assertValidationError(token, "pas du json", "config", "INVALID_THEME_CONFIG");

    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from design_system_themes where built_in = false", Integer.class))
        .isZero();
    assertThat(entriesAfter(before)).isEmpty();
  }

  @Test
  void rejectsDuplicateThemeLabelsIgnoringCaseWithoutAudit() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.theme@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long before = maxAuditSequence();

    client
        .post()
        .uri("/api/v1/design-system/themes")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"label\":\"Thème Perso\",\"config\":{}}")
        .exchange()
        .expectStatus()
        .isCreated();
    long beforeDuplicate = maxAuditSequence();

    for (String duplicate : List.of("thème perso", "THÈME PERSO", "océan", "PAPIER & ENCRE")) {
      EntityExchangeResult<String> response =
          client
              .post()
              .uri("/api/v1/design-system/themes")
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
              .contentType(MediaType.APPLICATION_JSON)
              .body("{\"label\":\"" + duplicate + "\",\"config\":{}}")
              .exchange()
              .expectStatus()
              .isEqualTo(409)
              .expectBody(String.class)
              .returnResult();
      assertThat(body(response).path("code").asString()).isEqualTo("THEME_LABEL_ALREADY_EXISTS");
    }

    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from design_system_themes where built_in = false", Integer.class))
        .isEqualTo(1);
    assertThat(entriesAfter(before)).hasSize(1);
    assertThat(entriesAfter(beforeDuplicate)).isEmpty();
    assertThat(maxAuditSequence() - before).isEqualTo(1);
  }

  @Test
  void exposesThemeAdministrationOperationsInTheRuntimeOpenApiDocument() {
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

    JsonNode themesPath = document.path("paths").path("/api/v1/design-system/themes");
    assertThat(themesPath.path("get").path("operationId").asString())
        .isEqualTo("listDesignSystemThemes");
    assertThat(themesPath.path("post").path("operationId").asString())
        .isEqualTo("importDesignSystemTheme");
    JsonNode themePath = document.path("paths").path("/api/v1/design-system/themes/{key}");
    assertThat(themePath.path("delete").path("operationId").asString())
        .isEqualTo("deleteDesignSystemTheme");
    assertThat(themePath.path("delete").path("responses").has("204")).isTrue();
    assertThat(themePath.path("delete").path("responses").has("409")).isTrue();
    JsonNode defaultPath =
        document.path("paths").path("/api/v1/design-system/themes/{key}/default");
    assertThat(defaultPath.path("put").path("operationId").asString())
        .isEqualTo("setDefaultDesignSystemTheme");
    assertThat(defaultPath.path("put").path("responses").has("204")).isTrue();
    assertThat(defaultPath.path("put").path("responses").has("404")).isTrue();
    assertThat(document.path("components").path("schemas").has("DesignSystemThemeImportRequest"))
        .isTrue();
    assertThat(
            document
                .path("paths")
                .path("/api/v1/design-system/catalog")
                .path("get")
                .path("operationId")
                .asString())
        .isEqualTo("getDesignSystemCatalog");
  }

  @Test
  void setsTheDefaultThemeExclusivelyAndIdempotentlyWithAudit() {
    UUID adminPersonId =
        createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.theme@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long before = maxAuditSequence();

    client
        .put()
        .uri("/api/v1/design-system/themes/ocean/default")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(
            jdbcTemplate.queryForList(
                "select key from design_system_themes where is_default", String.class))
        .containsExactly("ocean");
    JsonNode catalog =
        body(
            client
                .get()
                .uri("/api/v1/design-system/catalog")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(catalog.path("defaultThemeKey").asString()).isEqualTo("ocean");
    JsonNode catalogThemes = catalog.path("themes");
    for (JsonNode theme : catalogThemes) {
      assertThat(theme.path("isDefault").asBoolean())
          .isEqualTo(theme.path("key").asString().equals("ocean"));
    }

    AuditEntry audit = singleEntryAfter(before);
    assertThat(audit.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_DEFAULT_THEME_CHANGED);
    assertThat(audit.actor()).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.personPseudonym()).isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(audit.details())
        .containsEntry("fromThemeKey", "papier-encre")
        .containsEntry("toThemeKey", "ocean");
    assertThat(audit.hash()).isEqualTo(audit.recalculateHash());

    long beforeIdempotent = maxAuditSequence();
    client
        .put()
        .uri("/api/v1/design-system/themes/ocean/default")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(entriesAfter(beforeIdempotent)).isEmpty();
    assertThat(
            jdbcTemplate.queryForList(
                "select key from design_system_themes where is_default", String.class))
        .containsExactly("ocean");
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from audit_logs"
                    + " where event_type = 'DESIGN_SYSTEM_DEFAULT_THEME_CHANGED'",
                Integer.class))
        .isEqualTo(1);

    EntityExchangeResult<String> unknown =
        client
            .put()
            .uri("/api/v1/design-system/themes/inconnu/default")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknown).path("code").asString()).isEqualTo("DESIGN_SYSTEM_THEME_NOT_FOUND");
    assertThat(entriesAfter(beforeIdempotent)).isEmpty();
  }

  @Test
  void deletesAnImportedThemeAuditsAndRemovesItFromCatalog() {
    UUID adminPersonId =
        createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.theme@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String key = insertImportedTheme("00000000-0000-7000-8000-000000000021", "Thème à supprimer");
    long before = maxAuditSequence();

    client
        .delete()
        .uri("/api/v1/design-system/themes/" + key)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from design_system_themes where key = ?", Integer.class, key))
        .isZero();
    JsonNode catalog =
        body(
            client
                .get()
                .uri("/api/v1/design-system/catalog")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(fieldValues(catalog.path("themes"), "key")).doesNotContain(key);

    AuditEntry audit = singleEntryAfter(before);
    assertThat(audit.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_THEME_DELETED);
    assertThat(audit.actor()).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.personPseudonym()).isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(audit.details())
        .containsEntry("themeKey", key)
        .containsEntry("label", "Thème à supprimer");
    assertThat(audit.hash()).isEqualTo(audit.recalculateHash());
  }

  @Test
  void deletesBuiltInThemesExceptTheCurrentDefaultWithStableCodes() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.theme@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String importedKey = insertImportedTheme("00000000-0000-7000-8000-000000000022", "Importé");
    Map<String, Object> oceanRow = builtInThemeRow("ocean");
    Map<String, Object> papierRow = builtInThemeRow("papier-encre");
    try {
      long before = maxAuditSequence();

      EntityExchangeResult<String> unknown =
          client
              .delete()
              .uri("/api/v1/design-system/themes/inconnu")
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
              .exchange()
              .expectStatus()
              .isNotFound()
              .expectBody(String.class)
              .returnResult();
      assertThat(body(unknown).path("code").asString()).isEqualTo("DESIGN_SYSTEM_THEME_NOT_FOUND");

      client
          .delete()
          .uri("/api/v1/design-system/themes/ocean")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .exchange()
          .expectStatus()
          .isNoContent();
      assertThat(themeCount("ocean")).isZero();
      JsonNode catalog =
          body(
              client
                  .get()
                  .uri("/api/v1/design-system/catalog")
                  .exchange()
                  .expectStatus()
                  .isOk()
                  .expectBody(String.class)
                  .returnResult());
      assertThat(fieldValues(catalog.path("themes"), "key")).doesNotContain("ocean");
      List<AuditEntry> afterOceanDeletion = entriesAfter(before);
      assertThat(afterOceanDeletion).hasSize(1);
      AuditEntry oceanAudit = afterOceanDeletion.getFirst();
      assertThat(oceanAudit.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_THEME_DELETED);
      assertThat(oceanAudit.details())
          .containsEntry("themeKey", "ocean")
          .containsEntry("label", "Océan");

      assertDeleteConflict(token, "papier-encre", "THEME_DEFAULT");
      assertThat(themeCount("papier-encre")).isEqualTo(1);
      assertThat(
              jdbcTemplate.queryForObject(
                  "select is_default from design_system_themes where key = 'papier-encre'",
                  Boolean.class))
          .isTrue();
      assertThat(entriesAfter(before)).hasSize(1);

      long beforeDefaultChange = maxAuditSequence();
      client
          .put()
          .uri("/api/v1/design-system/themes/" + importedKey + "/default")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .exchange()
          .expectStatus()
          .isNoContent();
      assertThat(entriesAfter(beforeDefaultChange))
          .hasSize(1)
          .allSatisfy(entry ->
              assertThat(entry.eventType())
                  .isEqualTo(AuditEventType.DESIGN_SYSTEM_DEFAULT_THEME_CHANGED));
      long beforeOldDefaultDeletion = maxAuditSequence();

      client
          .delete()
          .uri("/api/v1/design-system/themes/papier-encre")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .exchange()
          .expectStatus()
          .isNoContent();
      assertThat(themeCount("papier-encre")).isZero();
      List<AuditEntry> afterOldDefaultDeletion = entriesAfter(beforeOldDefaultDeletion);
      assertThat(afterOldDefaultDeletion).hasSize(1);
      AuditEntry papierAudit = afterOldDefaultDeletion.getFirst();
      assertThat(papierAudit.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_THEME_DELETED);
      assertThat(papierAudit.details())
          .containsEntry("themeKey", "papier-encre")
          .containsEntry("label", "Papier & Encre");

      assertDeleteConflict(token, importedKey, "THEME_DEFAULT");
      assertThat(themeCount(importedKey)).isEqualTo(1);
      assertThat(entriesAfter(beforeOldDefaultDeletion)).hasSize(1);
    } finally {
      jdbcTemplate.update("delete from design_system_themes where built_in = false");
      jdbcTemplate.update(
          "update design_system_themes set is_default = false where key <> 'papier-encre'");
      restoreThemeRow(oceanRow);
      restoreThemeRow(papierRow);
    }
  }

  @Test
  void deniesThemeMutationsWithoutTokenOrPermission() {
    UUID nonAdminPersonId =
        createAccount(Profile.ELEVE_ADHERENT, NON_ADMIN_SUBJECT, "eleve.theme@example.test");
    String token = IDENTITY.tokenFor(NON_ADMIN_SUBJECT);
    long before = maxAuditSequence();

    client
        .put()
        .uri("/api/v1/design-system/themes/ocean/default")
        .exchange()
        .expectStatus()
        .isUnauthorized();
    client
        .delete()
        .uri("/api/v1/design-system/themes/importe")
        .exchange()
        .expectStatus()
        .isUnauthorized();

    EntityExchangeResult<String> putDenied =
        client
            .put()
            .uri("/api/v1/design-system/themes/inconnu/default")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(putDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");
    EntityExchangeResult<String> deleteDenied =
        client
            .delete()
            .uri("/api/v1/design-system/themes/inconnu")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(deleteDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    List<AuditEntry> deniedEntries = entriesAfter(before);
    assertThat(deniedEntries).hasSize(2);
    assertThat(deniedEntries)
        .allSatisfy(entry -> {
          assertThat(entry.eventType()).isEqualTo(AuditEventType.ACCESS_DENIED);
          assertThat(entry.actor()).isEqualTo(NON_ADMIN_SUBJECT);
          assertThat(entry.personPseudonym()).isEqualTo(expectedPseudonym(nonAdminPersonId));
          assertThat(entry.details())
              .containsEntry("reason", "MISSING_PERMISSION")
              .containsEntry("permission", "identity/design-system/UPDATE");
        });
    assertThat(
            jdbcTemplate.queryForList(
                "select key from design_system_themes where is_default", String.class))
        .containsExactly("papier-encre");
  }

  @Test
  void rollsBackThemeMutationsWhenAuditWriteFailsInTheSameTransaction() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.theme@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String key = insertImportedTheme("00000000-0000-7000-8000-000000000023", "Audit bloqué");
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE OR REPLACE FUNCTION fail_design_system_theme_mutation_audit() RETURNS trigger AS $$
        BEGIN
          IF NEW.event_type IN ('DESIGN_SYSTEM_THEME_DELETED',
              'DESIGN_SYSTEM_DEFAULT_THEME_CHANGED') THEN
            RAISE EXCEPTION 'audit indisponible';
          END IF;
          RETURN NEW;
        END;
        $$ LANGUAGE plpgsql
        """);
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE TRIGGER trg_fail_design_system_theme_mutation_audit
        BEFORE INSERT ON audit_logs
        FOR EACH ROW EXECUTE FUNCTION fail_design_system_theme_mutation_audit()
        """);
    try {
      client
          .put()
          .uri("/api/v1/design-system/themes/ocean/default")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .exchange()
          .expectStatus()
          .is5xxServerError();
      client
          .delete()
          .uri("/api/v1/design-system/themes/" + key)
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .exchange()
          .expectStatus()
          .is5xxServerError();
      client
          .delete()
          .uri("/api/v1/design-system/themes/ocean")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .exchange()
          .expectStatus()
          .is5xxServerError();
    } finally {
      SharedTestInfrastructure.executeAsOwner(
          "DROP TRIGGER IF EXISTS trg_fail_design_system_theme_mutation_audit ON audit_logs");
      SharedTestInfrastructure.executeAsOwner(
          "DROP FUNCTION IF EXISTS fail_design_system_theme_mutation_audit()");
    }

    assertThat(
            jdbcTemplate.queryForList(
                "select key from design_system_themes where is_default", String.class))
        .containsExactly("papier-encre");
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from design_system_themes where key = ?", Integer.class, key))
        .isEqualTo(1);
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from design_system_themes where key = 'ocean'", Integer.class))
        .isEqualTo(1);
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where event_type in"
                    + " ('DESIGN_SYSTEM_THEME_DELETED', 'DESIGN_SYSTEM_DEFAULT_THEME_CHANGED')",
                Integer.class))
        .isZero();
  }

  private Map<String, Object> builtInThemeRow(String key) {
    return jdbcTemplate.queryForMap(
        """
        select key, label, built_in, is_default, config::text as config
        from design_system_themes where key = ?
        """,
        key);
  }

  private void restoreThemeRow(Map<String, Object> row) {
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, ?, ?, ?::jsonb)
        on conflict (key) do update set
          label = excluded.label,
          built_in = excluded.built_in,
          is_default = excluded.is_default,
          config = excluded.config
        """,
        row.get("key"),
        row.get("label"),
        row.get("built_in"),
        row.get("is_default"),
        row.get("config"));
  }

  private int themeCount(String key) {
    Integer count =
        jdbcTemplate.queryForObject(
            "select count(*) from design_system_themes where key = ?", Integer.class, key);
    return count == null ? 0 : count;
  }

  private String insertImportedTheme(String key, String label) {
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, false, false, '{"schemaVersion": 1}'::jsonb)
        """,
        key,
        label);
    return key;
  }

  private void assertDeleteConflict(String token, String key, String expectedCode) {
    EntityExchangeResult<String> response =
        client
            .delete()
            .uri("/api/v1/design-system/themes/" + key)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(response).path("code").asString()).isEqualTo(expectedCode);
  }

  private void assertValidationError(String token, String requestBody, String field, String code) {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/design-system/themes")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body(requestBody)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode error = body(response);
    assertThat(error.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    List<String> details = new ArrayList<>();
    for (JsonNode detail : error.path("details")) {
      details.add(detail.path("field").asString() + ":" + detail.path("code").asString());
    }
    assertThat(details).contains(field + ":" + code);
  }

  private UUID createAccount(Profile profile, String subject, String email) {
    Person person =
        personRepository.save(
            Person.create("Theme", "Test", LocalDate.of(1990, 1, 1), email, null));
    userAccountRepository.save(
        UserAccount.create(person.id(), subject, Set.of(profile)).acceptInvitation());
    return person.id();
  }

  private long maxAuditSequence() {
    Long value =
        jdbcTemplate.queryForObject(
            "select coalesce(max(sequence), 0) from audit_logs", Long.class);
    return value == null ? 0L : value;
  }

  private List<AuditEntry> entriesAfter(long sequence) {
    return auditLogRepository.findAllOrderedBySequence().stream()
        .filter(entry -> entry.sequence() > sequence)
        .toList();
  }

  private AuditEntry singleEntryAfter(long sequence) {
    List<AuditEntry> entries = entriesAfter(sequence);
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

  private static List<String> fieldValues(JsonNode array, String field) {
    List<String> values = new ArrayList<>();
    for (JsonNode item : array) {
      values.add(item.path(field).asString());
    }
    return values;
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
