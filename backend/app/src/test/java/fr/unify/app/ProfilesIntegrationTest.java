package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
class ProfilesIntegrationTest extends SharedIntegrationTest {

  private static final String ADMIN_SUBJECT = "subject-profiles-admin";
  private static final String INTERVENANT_SUBJECT = "subject-profiles-intervenant";
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final KeycloakAdminStub KEYCLOAK = SharedTestInfrastructure.KEYCLOAK;

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PersonRepository personRepository;
  @Autowired private UserAccountRepository userAccountRepository;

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
  void migratesV20WithProfilesSeedConstraintsAndProtectedPermissions() {
    Integer applied =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '20' and success = true",
            Integer.class);
    List<String> columns =
        jdbcTemplate.queryForList(
            """
            select column_name from information_schema.columns
            where table_schema = 'public' and table_name = 'profiles'
            order by ordinal_position
            """,
            String.class);
    List<Map<String, Object>> seeded =
        jdbcTemplate.queryForList(
            """
            select code, name_fr, name_ar, name_en, description_fr, description_ar,
                   description_en, color, mfa_required
            from profiles
            order by code
            """);
    List<String> profilePermissions =
        jdbcTemplate.queryForList(
            """
            select action from profile_permissions
            where profile = 'ADMINISTRATEUR' and module = 'identity' and feature = 'profile'
            order by action
            """,
            String.class);
    String auditConstraint =
        jdbcTemplate.queryForObject(
            """
            select pg_get_constraintdef(c.oid)
            from pg_constraint c join pg_class t on t.oid = c.conrelid
            where t.relname = 'audit_logs' and c.conname = 'ck_audit_logs_event_type'
            """,
            String.class);
    List<String> profileConstraints =
        jdbcTemplate.queryForList(
            """
            select conname from pg_constraint
            where conrelid in ('profiles'::regclass, 'user_account_profiles'::regclass,
                               'profile_permissions'::regclass,
                               'permission_matrix_changes'::regclass)
            order by conname
            """,
            String.class);
    List<Map<String, Object>> foreignKeys =
        jdbcTemplate.queryForList(
            """
            select conname, conrelid::regclass::text as table_name,
                   confrelid::regclass::text as referenced_table, confdeltype
            from pg_constraint
            where contype = 'f'
              and conrelid in ('user_account_profiles'::regclass,
                               'profile_permissions'::regclass,
                               'permission_matrix_changes'::regclass)
            """);

    assertThat(applied).isEqualTo(1);
    assertThat(columns)
        .containsExactly(
            "code",
            "name_fr",
            "name_ar",
            "name_en",
            "description_fr",
            "description_ar",
            "description_en",
            "color",
            "mfa_required",
            "created_at");
    assertThat(seeded).hasSize(5);
    Map<String, Map<String, Object>> byCode =
        seeded.stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    row -> String.valueOf(row.get("code")), row -> row));
    assertThat(byCode.keySet())
        .containsExactlyInAnyOrder(
            Profile.ADMINISTRATEUR,
            Profile.PERSONNEL_ADMINISTRATIF,
            Profile.INTERVENANT,
            Profile.ELEVE_ADHERENT,
            Profile.PARENT_RESPONSABLE_LEGAL);
    assertThat(byCode.get(Profile.ADMINISTRATEUR))
        .containsEntry("name_fr", "Administrateur")
        .containsEntry("name_ar", "مسؤول")
        .containsEntry("name_en", "Administrator")
        .containsEntry("color", "primary")
        .containsEntry("mfa_required", true)
        .containsEntry("description_fr", null);
    assertThat(byCode.get(Profile.PERSONNEL_ADMINISTRATIF))
        .containsEntry("name_fr", "Personnel administratif")
        .containsEntry("name_ar", "الطاقم الإداري")
        .containsEntry("name_en", "Administrative staff")
        .containsEntry("color", "warning")
        .containsEntry("mfa_required", true);
    assertThat(byCode.get(Profile.INTERVENANT))
        .containsEntry("name_fr", "Intervenant")
        .containsEntry("name_ar", "متدخل")
        .containsEntry("name_en", "Instructor")
        .containsEntry("color", "info")
        .containsEntry("mfa_required", false);
    assertThat(byCode.get(Profile.ELEVE_ADHERENT))
        .containsEntry("name_fr", "Élève / Adhérent")
        .containsEntry("name_ar", "تلميذ / منخرط")
        .containsEntry("name_en", "Student / Member")
        .containsEntry("color", "success")
        .containsEntry("mfa_required", false);
    assertThat(byCode.get(Profile.PARENT_RESPONSABLE_LEGAL))
        .containsEntry("name_fr", "Parent / Responsable légal")
        .containsEntry("name_ar", "ولي الأمر / المسؤول القانوني")
        .containsEntry("name_en", "Parent / Legal guardian")
        .containsEntry("color", "danger")
        .containsEntry("mfa_required", false);

    assertThat(profileConstraints)
        .contains("pk_profiles", "ck_profiles_color")
        .doesNotContain(
            "ck_user_account_profiles_profile",
            "ck_profile_permissions_profile",
            "ck_permission_matrix_changes_profile");
    assertThat(foreignKeys)
        .anySatisfy(row -> {
          assertThat(row.get("conname")).isEqualTo("fk_user_account_profiles_profile");
          assertThat(row.get("referenced_table")).isEqualTo("profiles");
          assertThat(row.get("confdeltype")).isEqualTo("r");
        })
        .anySatisfy(row -> {
          assertThat(row.get("conname")).isEqualTo("fk_profile_permissions_profile");
          assertThat(row.get("referenced_table")).isEqualTo("profiles");
          assertThat(row.get("confdeltype")).isEqualTo("c");
        })
        .noneSatisfy(
            row -> assertThat(row.get("table_name")).isEqualTo("permission_matrix_changes"));

    assertThat(profilePermissions).containsExactly("CREATE", "DELETE", "READ", "UPDATE");
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from profile_permissions where module = 'identity'"
                    + " and feature = 'profile' and profile <> 'ADMINISTRATEUR'",
                Integer.class))
        .isZero();
    assertThat(auditConstraint).contains("PROFILE_CREATED", "PROFILE_UPDATED", "PROFILE_DELETED");

    assertThatThrownBy(() ->
            jdbcTemplate.update(
                """
                insert into profiles (code, name_fr, name_ar, name_en, color, mfa_required)
                values ('DOUBLON', '  administrateur  ', 'اسم', 'Name', 'neutral', false)
                """))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() ->
            jdbcTemplate.update(
                """
                insert into profiles (code, name_fr, name_ar, name_en, color, mfa_required)
                values ('COULEUR', 'Couleur', 'لون', 'Color', 'rose', false)
                """))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void listsAndShowsProfilesOrderedWithMetadataAndAccountCounts() {
    insertCustomProfile("ACCUEIL", "Accueil", "الاستقبال", "Welcome desk", "info", false, 10);
    insertCustomProfile("SECURISE", "Sécurisé", "مؤمّن", "Secured", "danger", true, 20);
    UUID adminPersonId =
        createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.profiles@example.test");
    createAccount("ACCUEIL", "subject-accueil", "accueil.profiles@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);

    JsonNode profiles =
        body(
            client
                .get()
                .uri("/api/v1/profiles")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());

    assertThat(profiles.size()).isEqualTo(7);
    assertThat(profiles.valueStream().map(node -> node.path("code").asString()).toList())
        .containsExactly(
            Profile.ADMINISTRATEUR,
            Profile.PERSONNEL_ADMINISTRATIF,
            Profile.INTERVENANT,
            Profile.ELEVE_ADHERENT,
            Profile.PARENT_RESPONSABLE_LEGAL,
            "ACCUEIL",
            "SECURISE");
    JsonNode admin = profiles.get(0);
    assertThat(admin.path("nameFr").asString()).isEqualTo("Administrateur");
    assertThat(admin.path("nameAr").asString()).isEqualTo("مسؤول");
    assertThat(admin.path("nameEn").asString()).isEqualTo("Administrator");
    assertThat(admin.path("descriptionFr").isNull()).isTrue();
    assertThat(admin.path("descriptionAr").isNull()).isTrue();
    assertThat(admin.path("descriptionEn").isNull()).isTrue();
    assertThat(admin.path("color").asString()).isEqualTo("primary");
    assertThat(admin.path("mfaRequired").asBoolean()).isTrue();
    assertThat(admin.path("builtIn").asBoolean()).isTrue();
    assertThat(admin.path("immutable").asBoolean()).isTrue();
    assertThat(admin.path("accountCount").asLong()).isEqualTo(1);
    JsonNode accueil = profiles.get(5);
    assertThat(accueil.path("nameFr").asString()).isEqualTo("Accueil");
    assertThat(accueil.path("nameAr").asString()).isEqualTo("الاستقبال");
    assertThat(accueil.path("nameEn").asString()).isEqualTo("Welcome desk");
    assertThat(accueil.path("color").asString()).isEqualTo("info");
    assertThat(accueil.path("mfaRequired").asBoolean()).isFalse();
    assertThat(accueil.path("builtIn").asBoolean()).isFalse();
    assertThat(accueil.path("immutable").asBoolean()).isFalse();
    assertThat(accueil.path("accountCount").asLong()).isEqualTo(1);
    assertThat(profiles.get(1).path("immutable").asBoolean()).isFalse();

    JsonNode detail =
        body(
            client
                .get()
                .uri("/api/v1/profiles/ACCUEIL")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(detail.path("code").asString()).isEqualTo("ACCUEIL");
    assertThat(detail.path("accountCount").asLong()).isEqualTo(1);
    assertThat(detail.path("builtIn").asBoolean()).isFalse();

    JsonNode adminDetail =
        body(
            client
                .get()
                .uri("/api/v1/profiles/ADMINISTRATEUR")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(adminDetail.path("immutable").asBoolean()).isTrue();
    assertThat(adminDetail.path("accountCount").asLong()).isEqualTo(1);

    EntityExchangeResult<String> unknown =
        client
            .get()
            .uri("/api/v1/profiles/INCONNU")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknown).path("code").asString()).isEqualTo("PROFILE_NOT_FOUND");

    client.get().uri("/api/v1/profiles").exchange().expectStatus().isUnauthorized();
    client.get().uri("/api/v1/profiles/ADMINISTRATEUR").exchange().expectStatus().isUnauthorized();

    createAccount(Profile.INTERVENANT, INTERVENANT_SUBJECT, "intervenant.profiles@example.test");
    String intervenantToken = IDENTITY.tokenFor(INTERVENANT_SUBJECT);
    EntityExchangeResult<String> forbidden =
        client
            .get()
            .uri("/api/v1/profiles")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(forbidden).path("code").asString()).isEqualTo("ACCESS_DENIED");
    client
        .get()
        .uri("/api/v1/profiles/ACCUEIL")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isForbidden();
    assertThat(adminPersonId).isNotNull();
  }

  @Test
  void returnsMeWithEffectivePermissionsProfileDetailsAndParentInvariant() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.me.profiles@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    UUID targetPersonId =
        createAccount(Profile.PARENT_RESPONSABLE_LEGAL, "subject-parent", "parent.me@example.test");

    client
        .post()
        .uri("/api/v1/permission-matrix/profiles/ELEVE_ADHERENT/permissions")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"module\":\"person\",\"feature\":\"person\",\"action\":\"READ\"}")
        .exchange()
        .expectStatus()
        .isCreated();
    client
        .post()
        .uri("/api/v1/permission-matrix/profiles/PARENT_RESPONSABLE_LEGAL/permissions")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"module\":\"identity\",\"feature\":\"design-system\",\"action\":\"READ\"}")
        .exchange()
        .expectStatus()
        .isCreated();

    JsonNode me =
        body(
            client
                .get()
                .uri("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + IDENTITY.tokenFor("subject-parent"))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());

    assertThat(me.path("profiles").toString())
        .isEqualTo("[\"ELEVE_ADHERENT\",\"PARENT_RESPONSABLE_LEGAL\"]");
    assertThat(me.path("effectivePermissions").toString())
        .isEqualTo(
            "[{\"module\":\"identity\",\"feature\":\"design-system\",\"action\":\"READ\"},"
                + "{\"module\":\"person\",\"feature\":\"person\",\"action\":\"READ\"}]");
    assertThat(me.path("profileDetails").size()).isEqualTo(2);
    JsonNode eleveDetails = me.path("profileDetails").get(0);
    assertThat(eleveDetails.path("code").asString()).isEqualTo("ELEVE_ADHERENT");
    assertThat(eleveDetails.path("nameFr").asString()).isEqualTo("Élève / Adhérent");
    assertThat(eleveDetails.path("nameAr").asString()).isEqualTo("تلميذ / منخرط");
    assertThat(eleveDetails.path("nameEn").asString()).isEqualTo("Student / Member");
    assertThat(eleveDetails.path("color").asString()).isEqualTo("success");
    assertThat(eleveDetails.has("mfaRequired")).isFalse();
    JsonNode parentDetails = me.path("profileDetails").get(1);
    assertThat(parentDetails.path("code").asString()).isEqualTo("PARENT_RESPONSABLE_LEGAL");
    assertThat(parentDetails.path("color").asString()).isEqualTo("danger");
    assertThat(targetPersonId).isNotNull();

    EntityExchangeResult<String> removeSelfService =
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account/profiles/ELEVE_ADHERENT", targetPersonId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(removeSelfService).path("code").asString())
        .isEqualTo("SELF_SERVICE_PROFILE_REQUIRED");

    JsonNode assigned =
        body(
            client
                .post()
                .uri("/api/v1/persons/{personId}/account/profiles", targetPersonId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"profile\":\"INTERVENANT\"}")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(assigned.path("profiles").toString())
        .isEqualTo("[\"INTERVENANT\",\"ELEVE_ADHERENT\",\"PARENT_RESPONSABLE_LEGAL\"]");

    EntityExchangeResult<String> unknownAssign =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/profiles", targetPersonId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profile\":\"PROFIL_INCONNU\"}")
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknownAssign).path("code").asString()).isEqualTo("PROFILE_NOT_FOUND");
    EntityExchangeResult<String> unknownRemove =
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account/profiles/PROFIL_INCONNU", targetPersonId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknownRemove).path("code").asString()).isEqualTo("PROFILE_NOT_FOUND");
  }

  @Test
  void evaluatesMfaOnCustomProfileMetadataForAssignment() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.mfa.profiles@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    insertCustomProfile("SECURISE", "Sécurisé", "مؤمّن", "Secured", "danger", true, 10);
    insertCustomProfile("LIBRE", "Libre", "حر", "Free", "neutral", false, 11);
    UUID targetPersonId =
        createAccount(Profile.INTERVENANT, "subject-mfa-target", "mfa.target@example.test");

    client
        .post()
        .uri("/api/v1/persons/{personId}/account/profiles", targetPersonId)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profile\":\"LIBRE\"}")
        .exchange()
        .expectStatus()
        .isOk();
    assertThat(KEYCLOAK.requiredActions("subject-mfa-target")).doesNotContain("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.logoutSubjects()).isEmpty();

    client
        .post()
        .uri("/api/v1/persons/{personId}/account/profiles", targetPersonId)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profile\":\"SECURISE\"}")
        .exchange()
        .expectStatus()
        .isOk();
    assertThat(KEYCLOAK.requiredActions("subject-mfa-target")).contains("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.logoutSubjects()).containsExactly("subject-mfa-target");
  }

  @Test
  void matrixAcceptsAnyProfileCodeAndPreservesHistoryAfterDeletion() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.matrix.profiles@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    insertCustomProfile("LIBRE", "Libre", "حر", "Free", "neutral", false, 10);
    insertCustomProfile("ASSIGNE", "Assigné", "مخصص", "Assigned", "neutral", false, 11);
    createAccount("ASSIGNE", "subject-assigne", "assigne.profiles@example.test");

    JsonNode matrix =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(
            matrix
                .path("profiles")
                .valueStream()
                .map(node -> node.path("profile").asString())
                .toList())
        .containsExactly(
            Profile.ADMINISTRATEUR,
            Profile.PERSONNEL_ADMINISTRATIF,
            Profile.INTERVENANT,
            Profile.ELEVE_ADHERENT,
            Profile.PARENT_RESPONSABLE_LEGAL,
            "LIBRE",
            "ASSIGNE");

    JsonNode granted =
        body(
            client
                .post()
                .uri("/api/v1/permission-matrix/profiles/LIBRE/permissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"module\":\"identity\",\"feature\":\"design-system\",\"action\":\"READ\"}")
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody(String.class)
                .returnResult());
    assertThat(granted.path("profile").asString()).isEqualTo("LIBRE");
    assertThat(granted.path("permissions").size()).isEqualTo(1);

    JsonNode effective =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix/profiles/LIBRE/effective-permissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(effective.path("profile").asString()).isEqualTo("LIBRE");
    assertThat(effective.path("effectivePermissions").size()).isEqualTo(1);

    client
        .delete()
        .uri("/api/v1/permission-matrix/profiles/LIBRE/permissions/identity/design-system/READ")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .exchange()
        .expectStatus()
        .isOk();

    EntityExchangeResult<String> protectedPermission =
        client
            .delete()
            .uri(
                "/api/v1/permission-matrix/profiles/ADMINISTRATEUR/permissions/identity/profile/READ")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(protectedPermission).path("code").asString()).isEqualTo("PROTECTED_PERMISSION");

    EntityExchangeResult<String> unknownEffective =
        client
            .get()
            .uri("/api/v1/permission-matrix/profiles/INCONNU/effective-permissions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknownEffective).path("code").asString()).isEqualTo("PROFILE_NOT_FOUND");
    EntityExchangeResult<String> unknownGrant =
        client
            .post()
            .uri("/api/v1/permission-matrix/profiles/INCONNU/permissions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"module\":\"identity\",\"feature\":\"design-system\",\"action\":\"READ\"}")
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknownGrant).path("code").asString()).isEqualTo("PROFILE_NOT_FOUND");
    EntityExchangeResult<String> unknownRevoke =
        client
            .delete()
            .uri(
                "/api/v1/permission-matrix/profiles/INCONNU/permissions/identity/design-system/READ")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(unknownRevoke).path("code").asString()).isEqualTo("PROFILE_NOT_FOUND");

    assertThatThrownBy(() ->
            SharedTestInfrastructure.executeAsOwner("delete from profiles where code = 'ASSIGNE'"))
        .isInstanceOf(IllegalStateException.class);

    SharedTestInfrastructure.executeAsOwner("delete from profiles where code = 'LIBRE'");
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from profile_permissions where profile = 'LIBRE'", Integer.class))
        .isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from permission_matrix_changes where profile = 'LIBRE'",
                Integer.class))
        .isEqualTo(2);

    JsonNode history =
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
    assertThat(history.path("totalElements").asLong()).isEqualTo(2);
    assertThat(history.path("items").valueStream().map(node -> node.path("profile").asString()))
        .containsOnly("LIBRE");

    JsonNode matrixAfterDeletion =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(
            matrixAfterDeletion
                .path("profiles")
                .valueStream()
                .map(node -> node.path("profile").asString()))
        .containsExactly(
            Profile.ADMINISTRATEUR,
            Profile.PERSONNEL_ADMINISTRATIF,
            Profile.INTERVENANT,
            Profile.ELEVE_ADHERENT,
            Profile.PARENT_RESPONSABLE_LEGAL,
            "ASSIGNE");
  }

  @Test
  void delegatesProfileReadThroughMatrixAndExposesRuntimeOpenApi() {
    createAccount(Profile.ADMINISTRATEUR, ADMIN_SUBJECT, "admin.openapi.profiles@example.test");
    String adminToken = IDENTITY.tokenFor(ADMIN_SUBJECT);
    UUID intervenantPersonId =
        createAccount(Profile.INTERVENANT, INTERVENANT_SUBJECT, "intervenant.openapi@example.test");
    String intervenantToken = IDENTITY.tokenFor(INTERVENANT_SUBJECT);

    client
        .get()
        .uri("/api/v1/profiles")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
        .exchange()
        .expectStatus()
        .isForbidden();

    client
        .post()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"module\":\"identity\",\"feature\":\"profile\",\"action\":\"READ\"}")
        .exchange()
        .expectStatus()
        .isCreated();

    JsonNode profiles =
        body(
            client
                .get()
                .uri("/api/v1/profiles")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + intervenantToken)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(profiles.size()).isEqualTo(5);
    assertThat(intervenantPersonId).isNotNull();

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
                .path("/api/v1/profiles")
                .path("get")
                .path("operationId")
                .asString())
        .isEqualTo("listProfiles");
    assertThat(
            document
                .path("paths")
                .path("/api/v1/profiles/{code}")
                .path("get")
                .path("operationId")
                .asString())
        .isEqualTo("getProfile");
    assertThat(document.path("components").path("schemas").has("ProfileResponse")).isTrue();
    JsonNode profileProperties =
        document.path("components").path("schemas").path("ProfileResponse").path("properties");
    assertThat(profileProperties.has("code")).isTrue();
    assertThat(profileProperties.has("nameFr")).isTrue();
    assertThat(profileProperties.has("nameAr")).isTrue();
    assertThat(profileProperties.has("nameEn")).isTrue();
    assertThat(profileProperties.has("descriptionFr")).isTrue();
    assertThat(profileProperties.has("descriptionAr")).isTrue();
    assertThat(profileProperties.has("descriptionEn")).isTrue();
    assertThat(profileProperties.has("color")).isTrue();
    assertThat(profileProperties.has("mfaRequired")).isTrue();
    assertThat(profileProperties.has("builtIn")).isTrue();
    assertThat(profileProperties.has("immutable")).isTrue();
    assertThat(profileProperties.has("accountCount")).isTrue();
    JsonNode myProfileProperties =
        document.path("components").path("schemas").path("MyProfileResponse").path("properties");
    assertThat(myProfileProperties.has("effectivePermissions")).isTrue();
    assertThat(myProfileProperties.has("profileDetails")).isTrue();
    assertThat(
            document
                .path("components")
                .path("schemas")
                .path("MyProfileResponse")
                .path("properties")
                .path("profiles")
                .path("items")
                .has("enum"))
        .isFalse();
  }

  private UUID createAccount(String profileCode, String subject, String email) {
    Person person =
        personRepository.save(
            Person.create("Profiles", "Test", LocalDate.of(1990, 1, 1), email, null));
    userAccountRepository.save(
        UserAccount.create(person.id(), subject, Set.of(profileCode)).acceptInvitation());
    return person.id();
  }

  private void insertCustomProfile(
      String code,
      String nameFr,
      String nameAr,
      String nameEn,
      String color,
      boolean mfaRequired,
      int createdMinutesOffset) {
    OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(createdMinutesOffset);
    jdbcTemplate.update(
        """
        insert into profiles (
          code, name_fr, name_ar, name_en, description_fr, description_ar, description_en,
          color, mfa_required, created_at
        ) values (?, ?, ?, ?, null, null, null, ?, ?, ?)
        """,
        code,
        nameFr,
        nameAr,
        nameEn,
        color,
        mfaRequired,
        createdAt);
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
