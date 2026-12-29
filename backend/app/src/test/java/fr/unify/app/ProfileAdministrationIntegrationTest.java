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
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProfileAdministrationIntegrationTest extends SharedIntegrationTest {

  private static final String ADMIN_SUBJECT = "subject-profile-admin";
  private static final String INTERVENANT_SUBJECT = "subject-profile-intervenant";
  private static final String PSEUDONYM_KEY = SharedTestInfrastructure.PSEUDONYM_KEY;
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final KeycloakAdminStub KEYCLOAK = SharedTestInfrastructure.KEYCLOAK;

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
    jdbcTemplate.update("delete from user_account_profiles");
    jdbcTemplate.update("delete from user_accounts");
    jdbcTemplate.update("delete from persons");
    SharedTestInfrastructure.ownerJdbc().update("delete from permission_matrix_changes");
  }

  @AfterEach
  void restoreBuiltInProfiles() {
    restoreBuiltIn(
        Profile.ADMINISTRATEUR, "Administrateur", "مسؤول", "Administrator", "primary", true);
    restoreBuiltIn(
        Profile.PERSONNEL_ADMINISTRATIF,
        "Personnel administratif",
        "الطاقم الإداري",
        "Administrative staff",
        "warning",
        true);
    restoreBuiltIn(Profile.INTERVENANT, "Intervenant", "متدخل", "Instructor", "info", false);
    restoreBuiltIn(
        Profile.ELEVE_ADHERENT,
        "Élève / Adhérent",
        "تلميذ / منخرط",
        "Student / Member",
        "success",
        false);
    restoreBuiltIn(
        Profile.PARENT_RESPONSABLE_LEGAL,
        "Parent / Responsable légal",
        "ولي الأمر / المسؤول القانوني",
        "Parent / Legal guardian",
        "danger",
        false);
  }

  private void restoreBuiltIn(
      String code, String nameFr, String nameAr, String nameEn, String color, boolean mfaRequired) {
    jdbcTemplate.update(
        """
        update profiles
        set name_fr = ?, name_ar = ?, name_en = ?,
            description_fr = null, description_ar = null, description_en = null,
            color = ?, mfa_required = ?
        where code = ?
        """,
        nameFr,
        nameAr,
        nameEn,
        color,
        mfaRequired,
        code);
  }

  @Test
  void createsCustomProfileWithDefaultsGeneratedCodeAndAudit() {
    UUID adminPersonId =
        createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.crud@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long before = maxAuditSequence();

    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/profiles")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "nameFr": "  Accueil périscolaire  ",
                  "nameAr": "  الاستقبال  ",
                  "nameEn": "  After-school desk  "
                }
                """)
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();
    JsonNode created = body(response);
    String code = created.path("code").asString();
    assertThat(code).isEqualTo("ACCUEIL_PERISCOLAIRE");
    assertThat(created.path("nameFr").asString()).isEqualTo("Accueil périscolaire");
    assertThat(created.path("nameAr").asString()).isEqualTo("الاستقبال");
    assertThat(created.path("nameEn").asString()).isEqualTo("After-school desk");
    assertThat(created.path("descriptionFr").isNull()).isTrue();
    assertThat(created.path("descriptionAr").isNull()).isTrue();
    assertThat(created.path("descriptionEn").isNull()).isTrue();
    assertThat(created.path("color").asString()).isEqualTo("neutral");
    assertThat(created.path("mfaRequired").asBoolean()).isTrue();
    assertThat(created.path("builtIn").asBoolean()).isFalse();
    assertThat(created.path("immutable").asBoolean()).isFalse();
    assertThat(created.path("accountCount").asLong()).isZero();

    assertThat(profileCount(code)).isEqualTo(1);
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from profile_permissions where profile = ?", Integer.class, code))
        .isZero();
    AuditEntry audit = singleEntryAfter(before);
    assertThat(audit.eventType()).isEqualTo(AuditEventType.PROFILE_CREATED);
    assertThat(audit.actor()).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.personPseudonym()).isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(audit.details()).containsEntry("profile", code);
    assertThat(audit.hash()).isEqualTo(audit.recalculateHash());

    JsonNode second =
        body(
            client
                .post()
                .uri("/api/v1/profiles")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {
                      "nameFr": "Secours",
                      "nameAr": "الإنقاذ",
                      "nameEn": "Emergency",
                      "descriptionFr": "   ",
                      "descriptionAr": "وصف",
                      "descriptionEn": "  English description  ",
                      "color": "info",
                      "mfaRequired": false
                    }
                    """)
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody(String.class)
                .returnResult());
    assertThat(second.path("code").asString()).isEqualTo("SECOURS");
    assertThat(second.path("descriptionFr").isNull()).isTrue();
    assertThat(second.path("descriptionAr").asString()).isEqualTo("وصف");
    assertThat(second.path("descriptionEn").asString()).isEqualTo("English description");
    assertThat(second.path("color").asString()).isEqualTo("info");
    assertThat(second.path("mfaRequired").asBoolean()).isFalse();
  }

  @Test
  void validatesProfileFieldsWithStableDetailsAndNoAuditOnRefusal() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.validation@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    long before = maxAuditSequence();

    assertValidation(
        token, "{}", Map.of("nameFr", "REQUIRED", "nameAr", "REQUIRED", "nameEn", "REQUIRED"));
    assertValidation(
        token,
        """
        {"nameFr": "   ", "nameAr": "  ", "nameEn": "  "}
        """,
        Map.of("nameFr", "REQUIRED", "nameAr", "REQUIRED", "nameEn", "REQUIRED"));
    String tooLongName = "a".repeat(81);
    String tooLongDescription = "d".repeat(501);
    assertValidation(
        token,
        """
        {
          "nameFr": "%s",
          "nameAr": "%s",
          "nameEn": "%s",
          "descriptionFr": "%s",
          "descriptionAr": "%s",
          "descriptionEn": "%s"
        }
        """
            .formatted(
                tooLongName,
                tooLongName,
                tooLongName,
                tooLongDescription,
                tooLongDescription,
                tooLongDescription),
        Map.of(
            "nameFr", "TOO_LONG",
            "nameAr", "TOO_LONG",
            "nameEn", "TOO_LONG",
            "descriptionFr", "TOO_LONG",
            "descriptionAr", "TOO_LONG",
            "descriptionEn", "TOO_LONG"));
    assertValidation(
        token,
        """
        {"nameFr": "Couleur", "nameAr": "لون", "nameEn": "Color", "color": "rose"}
        """,
        Map.of("color", "INVALID_COLOR"));
    assertValidation(
        token,
        """
        {"nameFr": "Couleur vide", "nameAr": "لون", "nameEn": "Empty color", "color": ""}
        """,
        Map.of("color", "INVALID_COLOR"));
    EntityExchangeResult<String> malformed =
        client
            .post()
            .uri("/api/v1/profiles")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body("pas du json")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(malformed).path("code").asString()).isEqualTo("INVALID_REQUEST");
    assertValidation(
        token,
        """
        {
          "nameFr": " administrateur ",
          "nameAr": " متدخل ",
          "nameEn": "INSTRUCTOR"
        }
        """,
        Map.of(
            "nameFr", "NAME_ALREADY_EXISTS",
            "nameAr", "NAME_ALREADY_EXISTS",
            "nameEn", "NAME_ALREADY_EXISTS"));

    assertThat(entriesAfter(before)).isEmpty();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from profiles where code not in"
                    + " ('ADMINISTRATEUR','PERSONNEL_ADMINISTRATIF','INTERVENANT',"
                    + "'ELEVE_ADHERENT','PARENT_RESPONSABLE_LEGAL')",
                Integer.class))
        .isZero();
  }

  @Test
  void checksPermissionBeforeBodyValidationAndAuditsAccessDenied() {
    createAccount(Profile.INTERVENANT, INTERVENANT_SUBJECT, "intervenant.profiles@example.test");
    String token = IDENTITY.tokenFor(INTERVENANT_SUBJECT);
    long before = maxAuditSequence();

    client
        .post()
        .uri("/api/v1/profiles")
        .contentType(MediaType.APPLICATION_JSON)
        .body("{}")
        .exchange()
        .expectStatus()
        .isUnauthorized();

    EntityExchangeResult<String> createDenied =
        client
            .post()
            .uri("/api/v1/profiles")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{}")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(createDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");
    assertThat(body(createDenied).path("details").size()).isZero();
    EntityExchangeResult<String> malformedDenied =
        client
            .post()
            .uri("/api/v1/profiles")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.TEXT_PLAIN)
            .body("pas du json")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(malformedDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");
    EntityExchangeResult<String> updateDenied =
        client
            .put()
            .uri("/api/v1/profiles/INTERVENANT")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{}")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(updateDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");
    EntityExchangeResult<String> deleteDenied =
        client
            .delete()
            .uri("/api/v1/profiles/INCONNU")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(deleteDenied).path("code").asString()).isEqualTo("ACCESS_DENIED");

    List<AuditEntry> entries = entriesAfter(before);
    assertThat(entries).hasSize(4);
    assertThat(entries)
        .allSatisfy(entry -> assertThat(entry.eventType()).isEqualTo(AuditEventType.ACCESS_DENIED));
    assertThat(entries)
        .extracting(entry -> entry.details().get("permission"))
        .containsExactly(
            "identity/profile/CREATE",
            "identity/profile/CREATE",
            "identity/profile/UPDATE",
            "identity/profile/DELETE");
  }

  @Test
  void generatesUniqueCodesAvoidingReservedBuiltInsAndLimitsLength() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.codes@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);

    String first = createProfile(token, "Élève pilote", "تلميذ تجريبي", "Pilot student");
    String second = createProfile(token, "ELEVE_PILOTE", "طالب تجريبي", "Trainee student");
    String reserved = createProfile(token, "Administrateur!", "مدير!", "Administrator!");
    String longName = "Service " + "x".repeat(65);
    String longCode = createProfile(token, longName, "خدمة طويلة", "Long service");

    assertThat(first).isEqualTo("ELEVE_PILOTE");
    assertThat(second).isEqualTo("ELEVE_PILOTE_2");
    assertThat(reserved).isEqualTo("ADMINISTRATEUR_2");
    assertThat(longCode).hasSizeLessThanOrEqualTo(50).matches("[A-Z0-9_]+");

    String renamedName = "Élève pilote renommé";
    EntityExchangeResult<String> updated =
        client
            .put()
            .uri("/api/v1/profiles/" + first)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "nameFr": "%s",
                  "nameAr": "تلميذ تجريبي",
                  "nameEn": "Pilot student",
                  "color": "success",
                  "mfaRequired": true
                }
                """
                    .formatted(renamedName))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(updated).path("code").asString()).isEqualTo(first);
    assertThat(body(updated).path("nameFr").asString()).isEqualTo(renamedName);
  }

  @Test
  void recreatesDeletedProfileWithNewCodeAndWithoutRestoringHistory() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.recreate@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String code = createProfile(token, "Accueil", "الاستقبال", "Welcome");
    assertThat(code).isEqualTo("ACCUEIL");

    client
        .post()
        .uri("/api/v1/permission-matrix/profiles/" + code + "/permissions")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"module\":\"identity\",\"feature\":\"design-system\",\"action\":\"READ\"}")
        .exchange()
        .expectStatus()
        .isCreated();
    client
        .delete()
        .uri("/api/v1/profiles/" + code)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isNoContent();

    long beforeRecreate = maxAuditSequence();
    JsonNode recreated =
        body(
            client
                .post()
                .uri("/api/v1/profiles")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {"nameFr": "Accueil", "nameAr": "الاستقبال", "nameEn": "Welcome"}
                    """)
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody(String.class)
                .returnResult());
    String newCode = recreated.path("code").asString();
    assertThat(newCode).isNotEqualTo("ACCUEIL").isEqualTo("ACCUEIL_2");
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from profile_permissions where profile = ?",
                Integer.class,
                newCode))
        .isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from permission_matrix_changes where profile = 'ACCUEIL'",
                Integer.class))
        .isEqualTo(1);
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from permission_matrix_changes where profile = ?",
                Integer.class,
                newCode))
        .isZero();
    assertThat(entriesAfter(beforeRecreate))
        .hasSize(1)
        .allSatisfy(entry -> {
          assertThat(entry.eventType()).isEqualTo(AuditEventType.PROFILE_CREATED);
          assertThat(entry.details()).containsEntry("profile", newCode);
        });
  }

  @Test
  void updatesProfilesAuditsChangedFieldsAndRejectsAdministrator() {
    UUID adminPersonId =
        createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.update@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String code = createProfile(token, "Accueil", "الاستقبال", "Welcome");

    long beforeUpdate = maxAuditSequence();
    JsonNode updated =
        body(
            client
                .put()
                .uri("/api/v1/profiles/" + code)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {
                      "nameFr": "  Accueil rénové  ",
                      "nameAr": "الاستقبال الجديد",
                      "nameEn": "Renewed welcome",
                      "descriptionFr": "  Description  ",
                      "descriptionAr": "  وصف عربي  ",
                      "descriptionEn": "English",
                      "color": "warning",
                      "mfaRequired": false
                    }
                    """)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(updated.path("code").asString()).isEqualTo(code);
    assertThat(updated.path("nameFr").asString()).isEqualTo("Accueil rénové");
    assertThat(updated.path("descriptionFr").asString()).isEqualTo("Description");
    assertThat(updated.path("descriptionAr").asString()).isEqualTo("وصف عربي");
    assertThat(updated.path("descriptionEn").asString()).isEqualTo("English");
    assertThat(updated.path("color").asString()).isEqualTo("warning");
    assertThat(updated.path("mfaRequired").asBoolean()).isFalse();
    AuditEntry audit = singleEntryAfter(beforeUpdate);
    assertThat(audit.eventType()).isEqualTo(AuditEventType.PROFILE_UPDATED);
    assertThat(audit.actor()).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.personPseudonym()).isEqualTo(expectedPseudonym(adminPersonId));
    assertThat(audit.details()).containsEntry("profile", code);
    assertThat(audit.details().get("fields"))
        .contains("nameFr", "nameAr", "nameEn", "descriptionFr", "descriptionAr")
        .contains("descriptionEn", "color", "mfaRequired");
    assertThat(audit.hash()).isEqualTo(audit.recalculateHash());

    long beforeBuiltIn = maxAuditSequence();
    JsonNode builtIn =
        body(
            client
                .put()
                .uri("/api/v1/profiles/INTERVENANT")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {
                      "nameFr": "Animateur",
                      "nameAr": "منشّط",
                      "nameEn": "Facilitator",
                      "color": "warning",
                      "mfaRequired": true
                    }
                    """)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(builtIn.path("code").asString()).isEqualTo("INTERVENANT");
    assertThat(builtIn.path("nameFr").asString()).isEqualTo("Animateur");
    assertThat(builtIn.path("builtIn").asBoolean()).isTrue();
    assertThat(builtIn.path("immutable").asBoolean()).isFalse();
    assertThat(singleEntryAfter(beforeBuiltIn).details())
        .containsEntry("profile", "INTERVENANT")
        .containsEntry("fields", "nameFr,nameAr,nameEn,color,mfaRequired");

    long beforeAdmin = maxAuditSequence();
    EntityExchangeResult<String> adminUpdate =
        client
            .put()
            .uri("/api/v1/profiles/ADMINISTRATEUR")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "nameFr": "Super admin",
                  "nameAr": "مسؤول أعلى",
                  "nameEn": "Super admin",
                  "color": "danger",
                  "mfaRequired": false
                }
                """)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(adminUpdate).path("code").asString()).isEqualTo("PROFILE_IMMUTABLE");
    assertThat(entriesAfter(beforeAdmin)).isEmpty();
    assertThat(
            jdbcTemplate.queryForObject(
                "select name_fr from profiles where code = 'ADMINISTRATEUR'", String.class))
        .isEqualTo("Administrateur");

    EntityExchangeResult<String> unknown =
        client
            .put()
            .uri("/api/v1/profiles/INCONNU")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"nameFr": "X", "nameAr": "س", "nameEn": "X"}
                """)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknown).path("code").asString()).isEqualTo("PROFILE_NOT_FOUND");

    long beforeDuplicate = maxAuditSequence();
    EntityExchangeResult<String> duplicate =
        client
            .put()
            .uri("/api/v1/profiles/" + code)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "nameFr": "Animateur",
                  "nameAr": "الاستقبال الجديد",
                  "nameEn": "Renewed welcome"
                }
                """)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode duplicateError = body(duplicate);
    assertThat(duplicateError.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(detailCodes(duplicateError)).containsEntry("nameFr", "NAME_ALREADY_EXISTS");
    assertThat(entriesAfter(beforeDuplicate)).isEmpty();
  }

  @Test
  void deletesUnassignedCustomProfileCascadingPermissionsAndPreservingHistory() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.delete@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String code = createProfile(token, "Temporaire", "مؤقت", "Temporary");
    client
        .post()
        .uri("/api/v1/permission-matrix/profiles/" + code + "/permissions")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"module\":\"identity\",\"feature\":\"design-system\",\"action\":\"READ\"}")
        .exchange()
        .expectStatus()
        .isCreated();
    long beforeDelete = maxAuditSequence();

    client
        .delete()
        .uri("/api/v1/profiles/" + code)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(profileCount(code)).isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from profile_permissions where profile = ?", Integer.class, code))
        .isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from permission_matrix_changes where profile = ?",
                Integer.class,
                code))
        .isEqualTo(1);
    AuditEntry audit = singleEntryAfter(beforeDelete);
    assertThat(audit.eventType()).isEqualTo(AuditEventType.PROFILE_DELETED);
    assertThat(audit.actor()).isEqualTo(ADMIN_SUBJECT);
    assertThat(audit.details()).containsEntry("profile", code);

    JsonNode history =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix/history")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(history.path("items").get(0).path("profile").asString()).isEqualTo(code);
    JsonNode profiles =
        body(
            client
                .get()
                .uri("/api/v1/profiles")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(profiles.valueStream().map(node -> node.path("code").asString()))
        .doesNotContain(code);

    EntityExchangeResult<String> deletedAgain =
        client
            .delete()
            .uri("/api/v1/profiles/" + code)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(deletedAgain).path("code").asString()).isEqualTo("PROFILE_NOT_FOUND");
  }

  @Test
  void refusesDeletingAssignedCustomProfilesAndAllBuiltInProfiles() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.guards@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String code = createProfile(token, "Assigné", "مخصص", "Assigned");
    createAccount(code, "subject-assigned-profile", "assigned.profiles@example.test");
    long before = maxAuditSequence();

    EntityExchangeResult<String> assigned =
        client
            .delete()
            .uri("/api/v1/profiles/" + code)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(assigned).path("code").asString()).isEqualTo("PROFILE_ASSIGNED");
    assertThat(profileCount(code)).isEqualTo(1);

    for (String builtIn : Profile.CANONICAL_CODES) {
      EntityExchangeResult<String> response =
          client
              .delete()
              .uri("/api/v1/profiles/" + builtIn)
              .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
              .exchange()
              .expectStatus()
              .isEqualTo(409)
              .expectBody(String.class)
              .returnResult();
      assertThat(body(response).path("code").asString()).isEqualTo("PROFILE_UNDELETABLE");
      assertThat(profileCount(builtIn)).isEqualTo(1);
    }
    assertThat(entriesAfter(before)).isEmpty();
  }

  @Test
  void rollsBackProfileMutationsWhenAuditWriteFails() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.audit@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String existing = createProfile(token, "Existant", "موجود", "Existing");
    long beforeFailures = maxAuditSequence();
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE OR REPLACE FUNCTION fail_profile_audit() RETURNS trigger AS $$
        BEGIN
          IF NEW.event_type IN ('PROFILE_CREATED', 'PROFILE_UPDATED', 'PROFILE_DELETED') THEN
            RAISE EXCEPTION 'audit indisponible';
          END IF;
          RETURN NEW;
        END;
        $$ LANGUAGE plpgsql
        """);
    SharedTestInfrastructure.executeAsOwner(
        """
        CREATE TRIGGER trg_fail_profile_audit
        BEFORE INSERT ON audit_logs
        FOR EACH ROW EXECUTE FUNCTION fail_profile_audit()
        """);
    try {
      client
          .post()
          .uri("/api/v1/profiles")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .contentType(MediaType.APPLICATION_JSON)
          .body(
              """
              {"nameFr": "Bloqué", "nameAr": "محجوب", "nameEn": "Blocked"}
              """)
          .exchange()
          .expectStatus()
          .is5xxServerError();
      client
          .put()
          .uri("/api/v1/profiles/" + existing)
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .contentType(MediaType.APPLICATION_JSON)
          .body(
              """
              {"nameFr": "Modifié", "nameAr": "معدل", "nameEn": "Modified"}
              """)
          .exchange()
          .expectStatus()
          .is5xxServerError();
      client
          .delete()
          .uri("/api/v1/profiles/" + existing)
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .exchange()
          .expectStatus()
          .is5xxServerError();
    } finally {
      SharedTestInfrastructure.executeAsOwner(
          "DROP TRIGGER IF EXISTS trg_fail_profile_audit ON audit_logs");
      SharedTestInfrastructure.executeAsOwner("DROP FUNCTION IF EXISTS fail_profile_audit()");
    }

    assertThat(profileCount("BLOQUE")).isZero();
    Map<String, Object> row =
        jdbcTemplate.queryForMap(
            "select name_fr, name_ar, name_en from profiles where code = ?", existing);
    assertThat(row.get("name_fr")).isEqualTo("Existant");
    assertThat(row.get("name_ar")).isEqualTo("موجود");
    assertThat(row.get("name_en")).isEqualTo("Existing");
    assertThat(entriesAfter(beforeFailures)).isEmpty();
  }

  @Test
  void enforcesMfaOnActiveHoldersOnlyWhenSwitchingToTrueAndNeverRemovesTotp() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.mfa@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String code = createProfileWithMfa(token, "Sécurisé", "مؤمّن", "Secured", false);
    createAccount(code, "subject-mfa-plain", "mfa.plain@example.test");
    UUID adminHolderPerson =
        createAccount(Profile.ADMINISTRATEUR, "subject-mfa-admin", "mfa.admin@example.test");
    userAccountRepository.save(
        userAccountRepository.findBySubject("subject-mfa-admin").orElseThrow().assignProfile(code));
    createDisabledAccount(code, "subject-mfa-disabled", "mfa.disabled@example.test");
    assertThat(adminHolderPerson).isNotNull();

    long before = maxAuditSequence();
    JsonNode updated =
        body(
            client
                .put()
                .uri("/api/v1/profiles/" + code)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {
                      "nameFr": "Sécurisé",
                      "nameAr": "مؤمّن",
                      "nameEn": "Secured",
                      "color": "danger",
                      "mfaRequired": true
                    }
                    """)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(updated.path("mfaRequired").asBoolean()).isTrue();
    assertThat(KEYCLOAK.logoutSubjects()).containsExactly("subject-mfa-plain");
    assertThat(KEYCLOAK.requiredActions("subject-mfa-plain")).contains("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.requiredActions("subject-mfa-admin")).contains("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.requiredActions("subject-mfa-disabled")).doesNotContain("CONFIGURE_TOTP");
    AuditEntry audit = singleEntryAfter(before);
    assertThat(audit.eventType()).isEqualTo(AuditEventType.PROFILE_UPDATED);
    assertThat(audit.details())
        .containsEntry("profile", code)
        .containsEntry("fields", "color,mfaRequired");

    KEYCLOAK.reset();
    client
        .put()
        .uri("/api/v1/profiles/" + code)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {
              "nameFr": "Sécurisé",
              "nameAr": "مؤمّن",
              "nameEn": "Secured",
              "color": "danger",
              "mfaRequired": false
            }
            """)
        .exchange()
        .expectStatus()
        .isOk();
    assertThat(KEYCLOAK.logoutSubjects()).isEmpty();
    assertThat(KEYCLOAK.requiredActions("subject-mfa-plain")).doesNotContain("CONFIGURE_TOTP");

    KEYCLOAK.reset();
    client
        .put()
        .uri("/api/v1/profiles/" + code)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {
              "nameFr": "Sécurisé",
              "nameAr": "مؤمّن",
              "nameEn": "Secured",
              "color": "success",
              "mfaRequired": false
            }
            """)
        .exchange()
        .expectStatus()
        .isOk();
    assertThat(KEYCLOAK.logoutSubjects()).isEmpty();
  }

  @Test
  void invitationWithCustomMfaProfileRequiresTotp() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles.invite@example.test");
    String token = IDENTITY.tokenFor(ADMIN_SUBJECT);
    String code = createProfileWithMfa(token, "Invitation MFA", "دعوة", "Mfa invite", true);
    Person person =
        personRepository.save(
            Person.create(
                "Invite", "Custom", LocalDate.of(1990, 1, 1), "invite.custom@example.test", null));

    client
        .post()
        .uri("/api/v1/persons/{personId}/account", person.id())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profiles\":[\"" + code + "\"]}")
        .exchange()
        .expectStatus()
        .isCreated();

    String subject = KEYCLOAK.subjectFor("invite.custom@example.test");
    assertThat(subject).isNotNull();
    assertThat(KEYCLOAK.requiredActions(subject)).contains("CONFIGURE_TOTP");
  }

  @Test
  void exposesProfileAdministrationOperationsInRuntimeOpenApi() {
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
    JsonNode collection = document.path("paths").path("/api/v1/profiles");
    assertThat(collection.path("get").path("operationId").asString()).isEqualTo("listProfiles");
    assertThat(collection.path("post").path("operationId").asString()).isEqualTo("createProfile");
    assertThat(collection.path("post").path("responses").has("201")).isTrue();
    JsonNode item = document.path("paths").path("/api/v1/profiles/{code}");
    assertThat(item.path("get").path("operationId").asString()).isEqualTo("getProfile");
    assertThat(item.path("put").path("operationId").asString()).isEqualTo("updateProfile");
    assertThat(item.path("put").path("responses").has("200")).isTrue();
    assertThat(item.path("put").path("responses").has("409")).isTrue();
    assertThat(item.path("delete").path("operationId").asString()).isEqualTo("deleteProfile");
    assertThat(item.path("delete").path("responses").has("204")).isTrue();
    assertThat(item.path("delete").path("responses").has("409")).isTrue();
    assertThat(document.path("components").path("schemas").has("ProfileRequest")).isTrue();
  }

  private String createProfile(String token, String nameFr, String nameAr, String nameEn) {
    return createProfileWithMfa(token, nameFr, nameAr, nameEn, true);
  }

  private String createProfileWithMfa(
      String token, String nameFr, String nameAr, String nameEn, boolean mfaRequired) {
    JsonNode created =
        body(
            client
                .post()
                .uri("/api/v1/profiles")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {"nameFr": "%s", "nameAr": "%s", "nameEn": "%s", "mfaRequired": %s}
                    """
                        .formatted(nameFr, nameAr, nameEn, mfaRequired))
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody(String.class)
                .returnResult());
    return created.path("code").asString();
  }

  private void assertValidation(String token, String requestBody, Map<String, String> expected) {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/profiles")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body(requestBody)
            .exchange()
            .expectBody(String.class)
            .returnResult();
    assertThat(response.getStatus().value()).isEqualTo(400);
    JsonNode error = body(response);
    assertThat(error.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(detailCodes(error)).containsAllEntriesOf(expected);
  }

  private static Map<String, String> detailCodes(JsonNode error) {
    Map<String, String> details = new java.util.LinkedHashMap<>();
    for (JsonNode detail : error.path("details")) {
      details.put(detail.path("field").asString(), detail.path("code").asString());
    }
    return details;
  }

  private int profileCount(String code) {
    Integer count =
        jdbcTemplate.queryForObject(
            "select count(*) from profiles where code = ?", Integer.class, code);
    return count == null ? 0 : count;
  }

  private UUID createAccount(String profile, String subject, String email) {
    Person person =
        personRepository.save(
            Person.create("Profiles", "Test", LocalDate.of(1990, 1, 1), email, null));
    userAccountRepository.save(
        UserAccount.create(person.id(), subject, Set.of(profile)).acceptInvitation());
    return person.id();
  }

  private void createDisabledAccount(String profile, String subject, String email) {
    Person person =
        personRepository.save(
            Person.create("Profiles", "Disabled", LocalDate.of(1990, 1, 1), email, null));
    userAccountRepository.save(
        UserAccount.create(person.id(), subject, Set.of(profile)).acceptInvitation().disable());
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

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
