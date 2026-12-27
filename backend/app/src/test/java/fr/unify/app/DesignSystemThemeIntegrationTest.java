package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DesignSystemThemeIntegrationTest extends SharedIntegrationTest {

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;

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
