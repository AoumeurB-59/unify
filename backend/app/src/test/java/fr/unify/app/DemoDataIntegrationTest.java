package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AuditChainVerification;
import fr.unify.identity.application.DemoDataLoadResult;
import fr.unify.identity.application.LoadDemoDataUseCase;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DemoDataIntegrationTest {

  private static final KeycloakAdminStub KEYCLOAK = new KeycloakAdminStub();
  private static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
    registry.add("unify.identity.keycloak.admin-url", KEYCLOAK::baseUrl);
    registry.add("unify.identity.keycloak.client-secret", () -> "backend-secret");
  }

  @AfterAll
  static void closeServers() {
    KEYCLOAK.close();
    OTLP.close();
  }

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private LoadDemoDataUseCase loadDemoDataUseCase;
  @Autowired private VerifyAuditChainUseCase verifyAuditChainUseCase;

  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  @Order(1)
  void loadsFictitiousAccountsCoveringAllFiveProfilesThroughKeycloakWithoutPassword() {
    assertThat(count("persons")).isEqualTo(5);
    assertThat(count("user_accounts")).isEqualTo(5);
    assertThat(count("user_account_profiles")).isEqualTo(9);

    List<Map<String, Object>> rows =
        jdbcTemplate.queryForList(
            """
            select p.email, p.last_name, p.first_name, p.birth_date, p.phone,
                   a.subject, a.status, a.invitation_status
            from persons p
            join user_accounts a on a.person_id = p.id
            order by p.email
            """);
    assertThat(rows)
        .extracting(row -> row.get("email"))
        .containsExactly(
            "admin.demo@example.test",
            "eleve.demo@example.test",
            "intervenant.demo@example.test",
            "parent.demo@example.test",
            "personnel.demo@example.test");
    assertThat(rows)
        .allSatisfy(row -> {
          assertThat(row.get("last_name")).isEqualTo("Demo");
          assertThat((String) row.get("first_name")).isNotBlank();
          assertThat(row.get("birth_date")).isNotNull();
          assertThat((String) row.get("phone")).startsWith("+33 6 00 00 00 0");
          assertThat((String) row.get("subject")).isNotBlank();
          assertThat(row.get("status")).isEqualTo("ACTIVE");
          assertThat(row.get("invitation_status")).isEqualTo("PENDING");
        });
    assertThat(rows.stream().map(row -> row.get("subject")).distinct().count()).isEqualTo(5);

    Map<String, Set<String>> profilesByEmail = profilesByEmail();
    assertThat(profilesByEmail)
        .containsEntry("admin.demo@example.test", Set.of("ADMINISTRATEUR", "ELEVE_ADHERENT"))
        .containsEntry(
            "personnel.demo@example.test", Set.of("PERSONNEL_ADMINISTRATIF", "ELEVE_ADHERENT"))
        .containsEntry("intervenant.demo@example.test", Set.of("INTERVENANT", "ELEVE_ADHERENT"))
        .containsEntry("eleve.demo@example.test", Set.of("ELEVE_ADHERENT"))
        .containsEntry(
            "parent.demo@example.test", Set.of("PARENT_RESPONSABLE_LEGAL", "ELEVE_ADHERENT"));
    assertThat(profilesByEmail.values().stream().flatMap(Set::stream).collect(Collectors.toSet()))
        .containsExactlyInAnyOrder(
            "ADMINISTRATEUR",
            "PERSONNEL_ADMINISTRATIF",
            "INTERVENANT",
            "ELEVE_ADHERENT",
            "PARENT_RESPONSABLE_LEGAL");

    assertThat(KEYCLOAK.createUserCount()).isEqualTo(5);
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(5);
    assertThat(KEYCLOAK.createdUserBodies()).hasSize(5);
    for (String body : KEYCLOAK.createdUserBodies()) {
      JsonNode payload = json.readTree(body);
      assertThat(payload.path("username").asString()).isEqualTo(payload.path("email").asString());
      assertThat(payload.path("email").asString()).endsWith("@example.test");
      assertThat(payload.path("firstName").asString()).isNotBlank();
      assertThat(payload.path("lastName").asString()).isEqualTo("Demo");
      assertThat(payload.path("enabled").asBoolean()).isTrue();
      assertThat(payload.path("emailVerified").asBoolean()).isFalse();
      assertThat(payload.has("credentials")).isFalse();
      assertThat(payload.has("password")).isFalse();
      assertThat(texts(payload.path("requiredActions")))
          .containsExactlyInAnyOrder("UPDATE_PASSWORD", "VERIFY_EMAIL");
    }

    String adminSubject = KEYCLOAK.subjectFor("admin.demo@example.test");
    String personnelSubject = KEYCLOAK.subjectFor("personnel.demo@example.test");
    String intervenantSubject = KEYCLOAK.subjectFor("intervenant.demo@example.test");
    String eleveSubject = KEYCLOAK.subjectFor("eleve.demo@example.test");
    String parentSubject = KEYCLOAK.subjectFor("parent.demo@example.test");
    assertThat(KEYCLOAK.requiredActions(adminSubject)).contains("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.requiredActions(personnelSubject)).contains("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.requiredActions(intervenantSubject)).doesNotContain("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.requiredActions(eleveSubject)).doesNotContain("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.requiredActions(parentSubject)).doesNotContain("CONFIGURE_TOTP");
    assertThat(KEYCLOAK.activationSubjects())
        .containsExactlyInAnyOrder(
            adminSubject, personnelSubject, intervenantSubject, eleveSubject, parentSubject);

    List<String> eventTypes =
        jdbcTemplate.queryForList(
            "select event_type from audit_logs order by sequence", String.class);
    assertThat(eventTypes)
        .containsExactly(
            "ACCOUNT_CREATED",
            "INVITATION_SENT",
            "ACCOUNT_CREATED",
            "INVITATION_SENT",
            "ACCOUNT_CREATED",
            "INVITATION_SENT",
            "ACCOUNT_CREATED",
            "INVITATION_SENT",
            "ACCOUNT_CREATED",
            "INVITATION_SENT");
    assertThat(
            jdbcTemplate.queryForList(
                "select distinct actor from audit_logs where event_type in"
                    + " ('ACCOUNT_CREATED', 'INVITATION_SENT')",
                String.class))
        .containsExactly("system");
    AuditChainVerification verification = verifyAuditChainUseCase.verify();
    assertThat(verification.valid()).isTrue();
    assertThat(verification.checkedEntries()).isEqualTo(10);
  }

  @Test
  @Order(2)
  void replayingLoadIsIdempotentAndRestoresMissingAccountWithoutDuplicates() {
    DemoDataLoadResult replay = loadDemoDataUseCase.load(DemoAccounts.fakeAccounts());

    assertThat(replay).isEqualTo(new DemoDataLoadResult(0, 5));
    assertThat(count("persons")).isEqualTo(5);
    assertThat(count("user_accounts")).isEqualTo(5);
    assertThat(count("user_account_profiles")).isEqualTo(9);
    assertThat(count("audit_logs")).isEqualTo(10);
    assertThat(KEYCLOAK.createUserCount()).isEqualTo(5);
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(5);

    UUID elevePersonId =
        jdbcTemplate.queryForObject(
            "select id from persons where email = 'eleve.demo@example.test'", UUID.class);
    String originalSubject = KEYCLOAK.subjectFor("eleve.demo@example.test");
    jdbcTemplate.update(
        "delete from user_account_profiles where user_account_id ="
            + " (select id from user_accounts where person_id = ?)",
        elevePersonId);
    jdbcTemplate.update("delete from user_accounts where person_id = ?", elevePersonId);

    DemoDataLoadResult restored = loadDemoDataUseCase.load(DemoAccounts.fakeAccounts());

    assertThat(restored).isEqualTo(new DemoDataLoadResult(1, 4));
    assertThat(count("persons")).isEqualTo(5);
    assertThat(count("user_accounts")).isEqualTo(5);
    assertThat(count("user_account_profiles")).isEqualTo(9);
    assertThat(count("audit_logs")).isEqualTo(12);
    assertThat(KEYCLOAK.createUserCount()).isEqualTo(5);
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(6);
    assertThat(KEYCLOAK.subjectFor("eleve.demo@example.test")).isEqualTo(originalSubject);
    assertThat(
            jdbcTemplate.queryForObject(
                "select subject from user_accounts where person_id = ?",
                String.class,
                elevePersonId))
        .isEqualTo(originalSubject);
    assertThat(profilesByEmail())
        .containsEntry("eleve.demo@example.test", Set.of("ELEVE_ADHERENT"));
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();
  }

  private Map<String, Set<String>> profilesByEmail() {
    Map<String, Set<String>> result = new java.util.LinkedHashMap<>();
    jdbcTemplate.query(
        """
        select p.email, up.profile
        from user_account_profiles up
        join user_accounts a on a.id = up.user_account_id
        join persons p on p.id = a.person_id
        order by p.email, up.profile
        """,
        row -> {
          result
              .computeIfAbsent(row.getString("email"), key -> new java.util.HashSet<>())
              .add(row.getString("profile"));
        });
    return result;
  }

  private int count(String table) {
    Integer count = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
    return count == null ? 0 : count;
  }

  private static List<String> texts(JsonNode array) {
    return java.util.stream.StreamSupport.stream(array.spliterator(), false)
        .map(JsonNode::asString)
        .toList();
  }
}
