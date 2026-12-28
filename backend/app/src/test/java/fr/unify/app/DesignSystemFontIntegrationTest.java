package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DesignSystemFontIntegrationTest extends SharedIntegrationTest {

  private static final String PSEUDONYM_KEY = SharedTestInfrastructure.PSEUDONYM_KEY;
  private static final String ADMIN_SUBJECT = "subject-font-admin";
  private static final String NON_ADMIN_SUBJECT = "subject-font-non-admin";
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final String BOUNDARY = "----UnifyFontTestBoundary";
  private static final MediaType MULTIPART =
      MediaType.parseMediaType("multipart/form-data; boundary=" + BOUNDARY);
  private static final byte[] SAMPLE_FONT =
      "wOF2-sample-variable-font-payload".getBytes(StandardCharsets.ISO_8859_1);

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
    removeImportedFonts();
  }

  @AfterEach
  void removeImportedFonts() {
    jdbcTemplate.update("delete from design_system_fonts");
  }

  @Test
  void migratesFontsTableConstraintsIndexesPrivilegesAndAuditEvents() {
    Integer migration =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '19' and success = true",
            Integer.class);
    List<String> columns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'design_system_fonts'
            order by ordinal_position
            """,
            String.class);
    List<String> constraints =
        jdbcTemplate.queryForList(
            """
            select conname from pg_constraint
            where conrelid = 'design_system_fonts'::regclass
            order by conname
            """,
            String.class);
    Map<String, String> indexes =
        jdbcTemplate
            .query(
                """
                select indexname, indexdef from pg_indexes
                where schemaname = 'public' and tablename = 'design_system_fonts'
                """,
                (resultSet, rowNumber) ->
                    Map.entry(resultSet.getString("indexname"), resultSet.getString("indexdef")))
            .stream()
            .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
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
        .containsExactly(
            "key", "label", "category", "file_content", "sha256", "byte_size", "created_at");
    assertThat(constraints)
        .contains(
            "pk_design_system_fonts",
            "ck_design_system_fonts_key_format",
            "ck_design_system_fonts_label_not_blank",
            "ck_design_system_fonts_category",
            "ck_design_system_fonts_content_not_empty",
            "ck_design_system_fonts_sha256_format",
            "ck_design_system_fonts_byte_size");
    assertThat(indexes).containsKey("uq_design_system_fonts_label_lower");
    assertThat(indexes.get("uq_design_system_fonts_label_lower")).contains("lower");
    assertThat(hasTablePrivilege("design_system_fonts", "SELECT")).isTrue();
    assertThat(hasTablePrivilege("design_system_fonts", "INSERT")).isTrue();
    assertThat(hasTablePrivilege("design_system_fonts", "DELETE")).isTrue();
    assertThat(hasTablePrivilege("design_system_fonts", "UPDATE")).isFalse();
    assertThat(auditConstraint)
        .contains(
            "DESIGN_SYSTEM_FONT_UPLOADED",
            "DESIGN_SYSTEM_FONT_DELETED",
            "DESIGN_SYSTEM_THEME_IMPORTED",
            "DESIGN_SYSTEM_THEME_DELETED",
            "DESIGN_SYSTEM_DEFAULT_THEME_CHANGED");
  }

  @Test
  void enforcesFontTableConstraints() {
    assertThatThrownBySql(
        "insert into design_system_fonts (key, label, category, file_content, sha256, byte_size)"
            + " values ('Manrope', 'Manrope', 'latin', decode('774f4632', 'hex'), repeat('a', 64), 4)");
    assertThatThrownBySql(
        "insert into design_system_fonts (key, label, category, file_content, sha256, byte_size)"
            + " values ('manrope', '   ', 'latin', decode('774f4632', 'hex'), repeat('a', 64), 4)");
    assertThatThrownBySql(
        "insert into design_system_fonts (key, label, category, file_content, sha256, byte_size)"
            + " values ('manrope', 'Manrope', 'cyrillic', decode('774f4632', 'hex'), repeat('a', 64), 4)");
    assertThatThrownBySql(
        "insert into design_system_fonts (key, label, category, file_content, sha256, byte_size)"
            + " values ('manrope', 'Manrope', 'latin', decode('', 'hex'), repeat('a', 64), 4)");
    assertThatThrownBySql(
        "insert into design_system_fonts (key, label, category, file_content, sha256, byte_size)"
            + " values ('manrope', 'Manrope', 'latin', decode('774f4632', 'hex'), 'hash', 4)");
    assertThatThrownBySql(
        "insert into design_system_fonts (key, label, category, file_content, sha256, byte_size)"
            + " values ('manrope', 'Manrope', 'latin', decode('774f4632', 'hex'), repeat('a', 64), 0)");
    jdbcTemplate.update(
        "insert into design_system_fonts (key, label, category, file_content, sha256, byte_size)"
            + " values ('manrope', 'Manrope', 'latin', decode('774f4632', 'hex'), repeat('a', 64), 4)");
    assertThatThrownBySql(
        "insert into design_system_fonts (key, label, category, file_content, sha256, byte_size)"
            + " values ('manrope', 'Autre', 'latin', decode('774f4632', 'hex'), repeat('b', 64), 4)");
    assertThatThrownBySql(
        "insert into design_system_fonts (key, label, category, file_content, sha256, byte_size)"
            + " values ('autre', 'MANROPE', 'latin', decode('774f4632', 'hex'), repeat('b', 64), 4)");
  }

  @Test
  void servesPublicCatalogWithBuiltInFontsAndImportedFontsSorted() {
    JsonNode emptyCatalog = catalog();

    assertThat(emptyCatalog.path("defaultThemeKey").asString()).isEqualTo("papier-encre");
    JsonNode builtInFonts = emptyCatalog.path("fonts");
    assertThat(builtInFonts.size()).isEqualTo(6);
    assertThat(fieldValues(builtInFonts, "key"))
        .containsExactly(
            "cairo", "geist", "geist-mono", "ibm-plex-sans-arabic", "inter", "noto-sans-arabic");
    assertThat(fieldValues(builtInFonts, "label"))
        .containsExactly(
            "Cairo", "Geist", "Geist Mono", "IBM Plex Sans Arabic", "Inter", "Noto Sans Arabic");
    assertThat(fieldValues(builtInFonts, "category"))
        .containsExactly("arabic", "latin", "mono", "arabic", "latin", "arabic");
    for (JsonNode font : builtInFonts) {
      assertThat(font.path("builtIn").asBoolean()).isTrue();
      assertThat(font.path("version").asString()).isNotBlank();
    }

    String sha256 = sha256Hex(SAMPLE_FONT);
    jdbcTemplate.update(
        """
        insert into design_system_fonts
          (key, label, category, file_content, sha256, byte_size)
        values ('manrope', 'Manrope', 'latin', ?, ?, ?)
        """,
        SAMPLE_FONT,
        sha256,
        SAMPLE_FONT.length);

    JsonNode catalogWithFont = catalog();
    JsonNode fonts = catalogWithFont.path("fonts");
    assertThat(fonts.size()).isEqualTo(7);
    assertThat(fieldValues(fonts, "key"))
        .containsExactly(
            "cairo",
            "geist",
            "geist-mono",
            "ibm-plex-sans-arabic",
            "inter",
            "noto-sans-arabic",
            "manrope");
    JsonNode imported = fonts.get(6);
    assertThat(imported.path("key").asString()).isEqualTo("manrope");
    assertThat(imported.path("label").asString()).isEqualTo("Manrope");
    assertThat(imported.path("category").asString()).isEqualTo("latin");
    assertThat(imported.path("builtIn").asBoolean()).isFalse();
    assertThat(imported.path("version").asString()).isEqualTo(sha256.substring(0, 12));
    assertThat(imported.has("sha256")).isFalse();
    assertThat(imported.has("byteSize")).isFalse();
  }

  @Test
  void importsAValidFontStoresMetadataServesFileAndAuditsUpload() throws Exception {
    UUID adminPersonId =
        createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.font@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long before = maxAuditSequence();
    String expectedSha256 = sha256Hex(SAMPLE_FONT);

    EntityExchangeResult<String> response =
        uploadFont(
                token,
                Map.of("key", "manrope", "label", "  Manrope  ", "category", "latin"),
                SAMPLE_FONT)
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();

    JsonNode created = body(response);
    assertThat(created.path("key").asString()).isEqualTo("manrope");
    assertThat(created.path("label").asString()).isEqualTo("Manrope");
    assertThat(created.path("category").asString()).isEqualTo("latin");
    assertThat(created.path("builtIn").asBoolean()).isFalse();
    assertThat(created.path("version").asString()).isEqualTo(expectedSha256.substring(0, 12));
    assertThat(created.path("sha256").asString()).isEqualTo(expectedSha256);
    assertThat(created.path("byteSize").asInt()).isEqualTo(SAMPLE_FONT.length);

    Map<String, Object> row =
        jdbcTemplate.queryForMap(
            """
            select label, category, encode(file_content, 'hex') as content_hex, sha256, byte_size
            from design_system_fonts where key = 'manrope'
            """);
    assertThat(row.get("label")).isEqualTo("Manrope");
    assertThat(row.get("category")).isEqualTo("latin");
    assertThat(row.get("content_hex")).isEqualTo(HexFormat.of().formatHex(SAMPLE_FONT));
    assertThat(row.get("sha256")).isEqualTo(expectedSha256);
    assertThat(row.get("byte_size")).isEqualTo(SAMPLE_FONT.length);

    AuditEntry audit = singleEntryAfter(before);
    assertThat(audit.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_FONT_UPLOADED);
    assertThat(audit.actor()).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.personPseudonym()).isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(audit.details())
        .containsEntry("fontKey", "manrope")
        .containsEntry("label", "Manrope")
        .containsEntry("category", "latin")
        .containsEntry("byteSize", String.valueOf(SAMPLE_FONT.length))
        .containsEntry("sha256", expectedSha256);
    assertThat(audit.hash()).isEqualTo(audit.recalculateHash());

    JsonNode adminList =
        body(
            client
                .get()
                .uri("/api/v1/design-system/fonts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(adminList.size()).isEqualTo(7);
    assertThat(adminList.get(0).path("key").asString()).isEqualTo("cairo");
    JsonNode listedImported = adminList.get(6);
    assertThat(listedImported.path("key").asString()).isEqualTo("manrope");
    assertThat(listedImported.path("builtIn").asBoolean()).isFalse();
    assertThat(listedImported.path("sha256").asString()).isEqualTo(expectedSha256);
    assertThat(listedImported.path("byteSize").asInt()).isEqualTo(SAMPLE_FONT.length);

    JsonNode publicCatalog = catalog();
    assertThat(publicCatalog.path("fonts").size()).isEqualTo(7);
    assertThat(publicCatalog.path("fonts").get(6).path("key").asString()).isEqualTo("manrope");

    EntityExchangeResult<byte[]> file =
        client
            .get()
            .uri("/api/v1/design-system/fonts/manrope/file?v=" + expectedSha256.substring(0, 12))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(byte[].class)
            .returnResult();
    assertThat(file.getResponseBody()).isEqualTo(SAMPLE_FONT);
    HttpHeaders headers = file.getResponseHeaders();
    assertThat(headers.getContentType()).isEqualTo(MediaType.parseMediaType("font/woff2"));
    assertThat(headers.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(headers.getFirst("ETag")).isEqualTo("\"" + expectedSha256 + "\"");
    assertThat(headers.getFirst("Cache-Control")).isEqualTo("public, max-age=31536000, immutable");
    assertThat(headers.getFirst("Content-Disposition"))
        .isEqualTo("inline; filename=\"manrope.woff2\"");

    assertNotFoundFile("geist");
    assertNotFoundFile("inconnu");
  }

  @Test
  void rejectsInvalidFontImportsWithStableValidationCodesAndNoAudit() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.font@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long before = maxAuditSequence();

    assertValidationError(
        uploadFont(token, Map.of("label", "Sans clé", "category", "latin"), SAMPLE_FONT),
        "key",
        "REQUIRED");
    assertValidationError(
        uploadFont(
            token, Map.of("key", "   ", "label", "Clé vide", "category", "latin"), SAMPLE_FONT),
        "key",
        "REQUIRED");
    assertValidationError(
        uploadFont(
            token,
            Map.of("key", "a".repeat(101), "label", "Trop long", "category", "latin"),
            SAMPLE_FONT),
        "key",
        "TOO_LONG");
    assertValidationError(
        uploadFont(
            token,
            Map.of("key", "Manrope", "label", "Majuscules", "category", "latin"),
            SAMPLE_FONT),
        "key",
        "INVALID_FONT_KEY");
    assertValidationError(
        uploadFont(token, Map.of("key", "manrope", "category", "latin"), SAMPLE_FONT),
        "label",
        "REQUIRED");
    assertValidationError(
        uploadFont(
            token, Map.of("key", "manrope", "label", "   ", "category", "latin"), SAMPLE_FONT),
        "label",
        "REQUIRED");
    assertValidationError(
        uploadFont(
            token,
            Map.of("key", "manrope", "label", "a".repeat(101), "category", "latin"),
            SAMPLE_FONT),
        "label",
        "TOO_LONG");
    assertValidationError(
        uploadFont(token, Map.of("key", "manrope", "label", "Manrope"), SAMPLE_FONT),
        "category",
        "REQUIRED");
    assertValidationError(
        uploadFont(
            token,
            Map.of("key", "manrope", "label", "Manrope", "category", "cyrillic"),
            SAMPLE_FONT),
        "category",
        "INVALID_CATEGORY");
    assertValidationError(
        uploadFont(token, Map.of("key", "manrope", "label", "Manrope", "category", "latin"), null),
        "file",
        "REQUIRED");
    assertValidationError(
        uploadFont(
            token, Map.of("key", "manrope", "label", "Manrope", "category", "latin"), new byte[0]),
        "file",
        "INVALID_FONT_FILE");
    assertValidationError(
        uploadFont(
            token,
            Map.of("key", "manrope", "label", "Manrope", "category", "latin"),
            "NOTW".getBytes(StandardCharsets.ISO_8859_1)),
        "file",
        "INVALID_FONT_FILE");
    byte[] tooLarge = new byte[2 * 1024 * 1024 + 1];
    System.arraycopy(SAMPLE_FONT, 0, tooLarge, 0, 4);
    assertValidationError(
        uploadFont(
            token, Map.of("key", "manrope", "label", "Manrope", "category", "latin"), tooLarge),
        "file",
        "FILE_TOO_LARGE");

    EntityExchangeResult<String> notMultipart =
        client
            .post()
            .uri("/api/v1/design-system/fonts")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"key\":\"manrope\"}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode notMultipartError = body(notMultipart);
    assertThat(notMultipartError.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(detailCodes(notMultipartError))
        .contains("key:REQUIRED", "label:REQUIRED", "category:REQUIRED", "file:REQUIRED");

    EntityExchangeResult<String> malformedMultipart =
        client
            .post()
            .uri("/api/v1/design-system/fonts")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .body("corps multipart malformé")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode malformedError = body(malformedMultipart);
    assertThat(malformedError.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(detailCodes(malformedError)).contains("file:REQUIRED");

    byte[] oversizedMultipart = new byte[3 * 1024 * 1024 + 1024];
    System.arraycopy(SAMPLE_FONT, 0, oversizedMultipart, 0, 4);
    EntityExchangeResult<String> oversizedResponse =
        uploadFont(
                token,
                Map.of("key", "manrope", "label", "Manrope", "category", "latin"),
                oversizedMultipart)
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode oversizedError = body(oversizedResponse);
    assertThat(oversizedError.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(detailCodes(oversizedError)).contains("file:FILE_TOO_LARGE");

    assertThat(
            jdbcTemplate.queryForObject("select count(*) from design_system_fonts", Integer.class))
        .isZero();
    assertThat(entriesAfter(before)).isEmpty();
  }

  @Test
  void rejectsFontKeyAndLabelCollisionsWithBuiltInAndImportedFontsWithoutAudit() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.font@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);

    uploadFont(
            token, Map.of("key", "manrope", "label", "Manrope", "category", "latin"), SAMPLE_FONT)
        .expectStatus()
        .isCreated();
    long before = maxAuditSequence();

    assertConflict(
        uploadFont(
            token,
            Map.of("key", "manrope", "label", "Autre libellé", "category", "latin"),
            SAMPLE_FONT),
        "FONT_KEY_ALREADY_EXISTS");
    assertConflict(
        uploadFont(
            token, Map.of("key", "autre", "label", "MANROPE", "category", "latin"), SAMPLE_FONT),
        "FONT_LABEL_ALREADY_EXISTS");
    assertConflict(
        uploadFont(
            token,
            Map.of("key", "geist", "label", "Geist Perso", "category", "latin"),
            SAMPLE_FONT),
        "FONT_KEY_ALREADY_EXISTS");
    assertConflict(
        uploadFont(
            token,
            Map.of("key", "geist-perso", "label", "GEIST", "category", "latin"),
            SAMPLE_FONT),
        "FONT_LABEL_ALREADY_EXISTS");

    assertThat(
            jdbcTemplate.queryForObject("select count(*) from design_system_fonts", Integer.class))
        .isEqualTo(1);
    assertThat(entriesAfter(before)).isEmpty();
  }

  @Test
  void deniesFontAdministrationWithoutTokenOrPermissionAndAuditsRefusals() {
    UUID nonAdminPersonId =
        createAccount(Profile.ELEVE_ADHERENT, NON_ADMIN_SUBJECT, "eleve.font@example.test");
    String token = IDENTITY.tokenFor(NON_ADMIN_SUBJECT);
    long before = maxAuditSequence();

    client.get().uri("/api/v1/design-system/fonts").exchange().expectStatus().isUnauthorized();
    client
        .post()
        .uri("/api/v1/design-system/fonts")
        .contentType(MediaType.TEXT_PLAIN)
        .body("sans jeton")
        .exchange()
        .expectStatus()
        .isUnauthorized();

    EntityExchangeResult<String> listDenied =
        client
            .get()
            .uri("/api/v1/design-system/fonts")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(listDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    EntityExchangeResult<String> wrongContentTypeDenied =
        client
            .post()
            .uri("/api/v1/design-system/fonts")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.TEXT_PLAIN)
            .body("corps invalide")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(wrongContentTypeDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    EntityExchangeResult<String> importDenied =
        uploadFont(
                token,
                Map.of("key", "Manrope", "label", "", "category", "inconnue"),
                "NOTW".getBytes(StandardCharsets.ISO_8859_1))
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(importDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    EntityExchangeResult<String> malformedMultipartDenied =
        client
            .post()
            .uri("/api/v1/design-system/fonts")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .body("corps multipart malformé")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(malformedMultipartDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    byte[] oversizedMultipart = new byte[3 * 1024 * 1024 + 1024];
    System.arraycopy(SAMPLE_FONT, 0, oversizedMultipart, 0, 4);
    EntityExchangeResult<String> oversizedDenied =
        uploadFont(
                token,
                Map.of("key", "manrope", "label", "Manrope", "category", "latin"),
                oversizedMultipart)
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(oversizedDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    List<AuditEntry> deniedEntries = entriesAfter(before);
    assertThat(deniedEntries).hasSize(5);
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
            "identity/design-system/UPDATE",
            "identity/design-system/UPDATE",
            "identity/design-system/UPDATE");
    assertThat(
            jdbcTemplate.queryForObject("select count(*) from design_system_fonts", Integer.class))
        .isZero();
  }

  @Test
  void rollsBackFontImportWhenAuditWriteFailsInTheSameTransaction() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.font@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE OR REPLACE FUNCTION fail_design_system_font_audit() RETURNS trigger AS $$
        BEGIN
          IF NEW.event_type = 'DESIGN_SYSTEM_FONT_UPLOADED' THEN
            RAISE EXCEPTION 'audit indisponible';
          END IF;
          RETURN NEW;
        END;
        $$ LANGUAGE plpgsql
        """);
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE TRIGGER trg_fail_design_system_font_audit
        BEFORE INSERT ON audit_logs
        FOR EACH ROW EXECUTE FUNCTION fail_design_system_font_audit()
        """);
    try {
      uploadFont(
              token, Map.of("key", "manrope", "label", "Manrope", "category", "latin"), SAMPLE_FONT)
          .expectStatus()
          .is5xxServerError();
    } finally {
      SharedTestInfrastructure.executeAsOwner(
          "DROP TRIGGER IF EXISTS trg_fail_design_system_font_audit ON audit_logs");
      SharedTestInfrastructure.executeAsOwner(
          "DROP FUNCTION IF EXISTS fail_design_system_font_audit()");
    }

    assertThat(
            jdbcTemplate.queryForObject("select count(*) from design_system_fonts", Integer.class))
        .isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where event_type = 'DESIGN_SYSTEM_FONT_UPLOADED'",
                Integer.class))
        .isZero();
  }

  @Test
  void deletesAnUnusedImportedFontAuditsAndRemovesItFromCatalogAndFile() {
    UUID adminPersonId =
        createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.font@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    insertImportedFont("manrope", "Manrope", "latin");
    long before = maxAuditSequence();

    client
        .delete()
        .uri("/api/v1/design-system/fonts/manrope")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(
            jdbcTemplate.queryForObject("select count(*) from design_system_fonts", Integer.class))
        .isZero();
    assertThat(fieldValues(catalog().path("fonts"), "key")).doesNotContain("manrope");
    assertNotFoundFile("manrope");

    AuditEntry audit = singleEntryAfter(before);
    assertThat(audit.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_FONT_DELETED);
    assertThat(audit.actor()).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.personPseudonym()).isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(audit.details())
        .containsEntry("fontKey", "manrope")
        .containsEntry("label", "Manrope")
        .containsEntry("category", "latin");
    assertThat(audit.hash()).isEqualTo(audit.recalculateHash());
  }

  @Test
  void refusesToDeleteBuiltInUnknownOrThemeReferencedFontsWithoutAudit() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.font@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    insertImportedFont("manrope", "Manrope", "latin");
    insertImportedFont("libre", "Libre", "latin");
    insertThemeConfig(
        "00000000-0000-7000-8000-000000000101",
        "Thème valide",
        """
        {"schemaVersion": 1, "typography": {"latin": "manrope"}}
        """);
    insertThemeConfig(
        "00000000-0000-7000-8000-000000000102",
        "Thème invalide arabe",
        """
        {"schemaVersion": 9, "typography": {"arabic": "manrope"}}
        """);
    insertThemeConfig(
        "00000000-0000-7000-8000-000000000103",
        "Thème invalide mono",
        """
        {"typography": {"mono": "manrope"}, "note": "libre"}
        """);
    long before = maxAuditSequence();

    assertDeleteFontError(token, "geist", 409, "FONT_BUILT_IN");
    assertDeleteFontError(token, "inconnu", 404, "FONT_NOT_FOUND");
    assertDeleteFontError(token, "manrope", 409, "FONT_IN_USE");

    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from design_system_fonts where key in ('manrope', 'libre')",
                Integer.class))
        .isEqualTo(2);
    assertThat(entriesAfter(before)).isEmpty();

    client
        .delete()
        .uri("/api/v1/design-system/fonts/libre")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(entriesAfter(before)).hasSize(1);
    assertThat(entriesAfter(before).getFirst().details()).containsEntry("fontKey", "libre");
  }

  @Test
  void deniesFontDeletionWithoutTokenOrPermissionAndAuditsRefusals() {
    UUID nonAdminPersonId =
        createAccount(Profile.ELEVE_ADHERENT, NON_ADMIN_SUBJECT, "eleve.font@example.test");
    String token = IDENTITY.tokenFor(NON_ADMIN_SUBJECT);
    insertImportedFont("manrope", "Manrope", "latin");

    client
        .delete()
        .uri("/api/v1/design-system/fonts/manrope")
        .exchange()
        .expectStatus()
        .isUnauthorized();

    long before = maxAuditSequence();
    for (String key : List.of("geist", "manrope", "inconnu")) {
      assertDeleteFontError(token, key, 403, "ACCESS_DENIED");
    }
    List<AuditEntry> deniedEntries = entriesAfter(before);
    assertThat(deniedEntries).hasSize(3);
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
            jdbcTemplate.queryForObject("select count(*) from design_system_fonts", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void rollsBackFontDeletionWhenAuditWriteFailsInTheSameTransaction() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.font@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    insertImportedFont("manrope", "Manrope", "latin");
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE OR REPLACE FUNCTION fail_design_system_font_delete_audit() RETURNS trigger AS $$
        BEGIN
          IF NEW.event_type = 'DESIGN_SYSTEM_FONT_DELETED' THEN
            RAISE EXCEPTION 'audit indisponible';
          END IF;
          RETURN NEW;
        END;
        $$ LANGUAGE plpgsql
        """);
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE TRIGGER trg_fail_design_system_font_delete_audit
        BEFORE INSERT ON audit_logs
        FOR EACH ROW EXECUTE FUNCTION fail_design_system_font_delete_audit()
        """);
    try {
      client
          .delete()
          .uri("/api/v1/design-system/fonts/manrope")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .exchange()
          .expectStatus()
          .is5xxServerError();
    } finally {
      SharedTestInfrastructure.executeAsOwner(
          "DROP TRIGGER IF EXISTS trg_fail_design_system_font_delete_audit ON audit_logs");
      SharedTestInfrastructure.executeAsOwner(
          "DROP FUNCTION IF EXISTS fail_design_system_font_delete_audit()");
    }

    assertThat(
            jdbcTemplate.queryForObject("select count(*) from design_system_fonts", Integer.class))
        .isEqualTo(1);
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where event_type = 'DESIGN_SYSTEM_FONT_DELETED'",
                Integer.class))
        .isZero();
  }

  private void insertImportedFont(String key, String label, String category) {
    jdbcTemplate.update(
        """
        insert into design_system_fonts
          (key, label, category, file_content, sha256, byte_size)
        values (?, ?, ?, ?, ?, ?)
        """,
        key,
        label,
        category,
        SAMPLE_FONT,
        sha256Hex(SAMPLE_FONT),
        SAMPLE_FONT.length);
  }

  private void insertThemeConfig(String key, String label, String config) {
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, false, false, ?::jsonb)
        """,
        key,
        label,
        config);
  }

  private void assertDeleteFontError(String token, String key, int status, String expectedCode) {
    EntityExchangeResult<String> response =
        client
            .delete()
            .uri("/api/v1/design-system/fonts/" + key)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isEqualTo(status)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(response).path("code").asString()).isEqualTo(expectedCode);
  }

  private RestTestClient.ResponseSpec uploadFont(
      String token, Map<String, String> fields, byte[] file) {
    MultipartRequest request =
        new MultipartRequest(
            client
                .post()
                .uri("/api/v1/design-system/fonts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MULTIPART));
    return request.body(fields, file).exchange();
  }

  private JsonNode catalog() {
    return body(
        client
            .get()
            .uri("/api/v1/design-system/catalog")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult());
  }

  private void assertNotFoundFile(String key) {
    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/design-system/fonts/" + key + "/file")
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(response).path("code").asString()).isEqualTo("DESIGN_SYSTEM_FONT_NOT_FOUND");
  }

  private void assertValidationError(
      RestTestClient.ResponseSpec response, String field, String code) {
    EntityExchangeResult<String> result =
        response.expectStatus().isBadRequest().expectBody(String.class).returnResult();
    JsonNode error = body(result);
    assertThat(error.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(detailCodes(error)).contains(field + ":" + code);
  }

  private void assertConflict(RestTestClient.ResponseSpec response, String expectedCode) {
    EntityExchangeResult<String> result =
        response.expectStatus().isEqualTo(409).expectBody(String.class).returnResult();
    assertThat(body(result).path("code").asString()).isEqualTo(expectedCode);
  }

  private void assertThatThrownBySql(String sql) {
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbcTemplate.update(sql))
        .isInstanceOf(org.springframework.dao.DataAccessException.class);
  }

  private boolean hasTablePrivilege(String table, String privilege) {
    Boolean result =
        jdbcTemplate.queryForObject(
            "select has_table_privilege(current_user, ?, ?)", Boolean.class, table, privilege);
    return Boolean.TRUE.equals(result);
  }

  private UUID createAccount(Profile profile, String subject, String email) {
    Person person =
        personRepository.save(Person.create("Font", "Test", LocalDate.of(1990, 1, 1), email, null));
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

  private static String sha256Hex(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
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

  private static List<String> detailCodes(JsonNode error) {
    List<String> details = new ArrayList<>();
    for (JsonNode detail : error.path("details")) {
      details.add(detail.path("field").asString() + ":" + detail.path("code").asString());
    }
    return details;
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }

  private final class MultipartRequest {
    private final RestTestClient.RequestBodySpec spec;

    private MultipartRequest(RestTestClient.RequestBodySpec spec) {
      this.spec = spec;
    }

    private RestTestClient.RequestHeadersSpec<?> body(Map<String, String> fields, byte[] file) {
      return spec.body(multipartBytes(fields, file));
    }
  }

  private static byte[] multipartBytes(Map<String, String> fields, byte[] file) {
    Map<String, String> orderedFields = new LinkedHashMap<>(fields);
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      for (Map.Entry<String, String> field : orderedFields.entrySet()) {
        out.write(
            ("--"
                    + BOUNDARY
                    + "\r\nContent-Disposition: form-data; name=\""
                    + field.getKey()
                    + "\"\r\n\r\n"
                    + field.getValue()
                    + "\r\n")
                .getBytes(StandardCharsets.UTF_8));
      }
      if (file != null) {
        out.write(
            ("--"
                    + BOUNDARY
                    + "\r\nContent-Disposition: form-data; name=\"file\";"
                    + " filename=\"manrope.woff2\"\r\nContent-Type: font/woff2\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        out.write(file);
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
      }
      out.write(("--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));
      return out.toByteArray();
    } catch (java.io.IOException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
