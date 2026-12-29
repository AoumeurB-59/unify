package fr.unify.identity.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.FakeProfileRepository;
import fr.unify.identity.application.GetPermissionMatrixUseCase;
import fr.unify.identity.application.ListPermissionMatrixChangesUseCase;
import fr.unify.identity.application.PermissionMatrixChangePage;
import fr.unify.identity.application.PermissionMatrixChangeRepository;
import fr.unify.identity.application.PermissionMatrixRepository;
import fr.unify.identity.application.PersonSummary;
import fr.unify.identity.application.UpdatePermissionMatrixUseCase;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.PermissionMatrixChange;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import fr.unify.shared.infrastructure.rest.ApiExceptionHandler;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class PermissionMatrixControllerTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000820");
  private static final String SUBJECT = "subject-admin";
  private static final Instant NOW = Instant.parse("2026-12-21T10:15:30.123456789Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final Permission PERSON_READ =
      new Permission("person", "person", PermissionAction.READ);
  private static final Permission PERSON_CREATE =
      new Permission("person", "person", PermissionAction.CREATE);

  private final JsonMapper json = JsonMapper.builder().build();
  private final InMemoryMatrix matrix = new InMemoryMatrix();
  private final InMemoryChanges changes = new InMemoryChanges();
  private final List<AuditEvent> auditEvents = new ArrayList<>();
  private boolean denied;
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    matrix.grant(
        Profile.ADMINISTRATEUR,
        IdentityPermissions.ACCOUNT_READ,
        IdentityPermissions.PERMISSION_MATRIX_READ,
        IdentityPermissions.PERMISSION_MATRIX_UPDATE,
        PERSON_READ);
    matrix.grant(Profile.INTERVENANT, PERSON_READ);
    Set<Permission> catalog = new HashSet<>(IdentityPermissions.all());
    catalog.add(PERSON_READ);
    catalog.add(PERSON_CREATE);
    UserAccount admin = UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.ADMINISTRATEUR));
    UserAccountRepository accounts =
        new UserAccountRepository() {
          @Override
          public UserAccount save(UserAccount account) {
            return account;
          }

          @Override
          public void delete(UserAccount account) {}

          @Override
          public Optional<UserAccount> findBySubject(String candidate) {
            return SUBJECT.equals(candidate) ? Optional.of(admin) : Optional.empty();
          }

          @Override
          public Optional<UserAccount> findByPersonId(UUID personId) {
            return PERSON_ID.equals(personId) ? Optional.of(admin) : Optional.empty();
          }

          @Override
          public boolean markInvitationAccepted(UUID accountId) {
            return false;
          }

          @Override
          public boolean existsByPersonId(UUID personId) {
            return PERSON_ID.equals(personId);
          }

          @Override
          public java.util.Map<String, Long> countAccountsByProfile() {
            return java.util.Map.of();
          }

          @Override
          public Optional<UserAccount> findAnyByProfile(String profile) {
            return Optional.empty();
          }
        };
    AuditLogRecorder recorder =
        new AuditLogRecorder() {
          @Override
          public AuditEntry record(AuditEvent event) {
            auditEvents.add(event);
            return null;
          }

          @Override
          public AuditEntry recordAccessDenied(AuditEvent event) {
            auditEvents.add(event);
            return null;
          }
        };
    var authorization =
        (fr.unify.shared.application.AuthorizationPort)
            permission -> {
              if (denied) {
                throw new AccessDeniedException("refus");
              }
            };
    FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
    GetPermissionMatrixUseCase getUseCase =
        new GetPermissionMatrixUseCase(matrix, profiles, () -> catalog, authorization);
    UpdatePermissionMatrixUseCase updateUseCase =
        new UpdatePermissionMatrixUseCase(
            matrix,
            changes,
            profiles,
            () -> catalog,
            authorization,
            () -> Optional.of(SUBJECT),
            accounts,
            personId -> "psn-" + personId,
            recorder,
            CLOCK);
    ListPermissionMatrixChangesUseCase listUseCase =
        new ListPermissionMatrixChangesUseCase(
            changes,
            authorization,
            accounts,
            personId ->
                PERSON_ID.equals(personId)
                    ? Optional.of(
                        new PersonSummary(
                            PERSON_ID,
                            "Dupont",
                            "Marie",
                            LocalDate.of(1990, 5, 12),
                            "marie.dupont@example.test"))
                    : Optional.empty());
    client =
        RestTestClient.bindToController(
                new PermissionMatrixController(getUseCase, updateUseCase, listUseCase))
            .configureServer(builder ->
                builder.setControllerAdvice(
                    new PermissionMatrixExceptionHandler(), new ApiExceptionHandler()))
            .build();
  }

  @Test
  void returnsMatrixCatalogAndEffectivePermissionsForAdministrator() {
    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/permission-matrix")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("profiles").size()).isEqualTo(5);
    JsonNode admin = body.path("profiles").get(0);
    assertThat(admin.path("profile").asString()).isEqualTo("ADMINISTRATEUR");
    assertThat(admin.path("permissions").size()).isEqualTo(4);
    assertThat(
            findPermission(admin.path("permissions"), "identity", "account", "READ")
                .path("removable")
                .asBoolean())
        .isFalse();
    assertThat(
            findPermission(admin.path("permissions"), "identity", "permission-matrix", "UPDATE")
                .path("removable")
                .asBoolean())
        .isFalse();
    assertThat(
            findPermission(admin.path("permissions"), "person", "person", "READ")
                .path("removable")
                .asBoolean())
        .isTrue();
    assertThat(admin.path("effectivePermissions").size()).isEqualTo(4);
    assertThat(
            findPermission(admin.path("effectivePermissions"), "identity", "account", "READ")
                .path("removable")
                .asBoolean())
        .isFalse();
    assertThat(body.path("profiles").get(3).path("profile").asString()).isEqualTo("ELEVE_ADHERENT");
    assertThat(body.path("profiles").get(3).path("permissions").size()).isZero();
    JsonNode catalog = body.path("catalog");
    assertThat(
            findPermission(catalog, "identity", "permission-matrix", "UPDATE")
                .path("removable")
                .asBoolean())
        .isFalse();
    assertThat(findPermission(catalog, "person", "person", "CREATE").path("removable").asBoolean())
        .isTrue();

    EntityExchangeResult<String> effective =
        client
            .get()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/effective-permissions")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    JsonNode effectiveBody = body(effective);
    assertThat(effectiveBody.path("profile").asString()).isEqualTo("INTERVENANT");
    assertThat(effectiveBody.path("effectivePermissions").size()).isEqualTo(1);
    assertThat(
            findPermission(effectiveBody.path("effectivePermissions"), "person", "person", "READ")
                .path("removable")
                .asBoolean())
        .isTrue();
  }

  @Test
  void grantsAndRevokesPermissionWithHistoryAndAudit() {
    EntityExchangeResult<String> granted =
        client
            .post()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"module": "person", "feature": "person", "action": "CREATE"}
                """)
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();

    JsonNode grantedBody = body(granted);
    assertThat(grantedBody.path("profile").asString()).isEqualTo("INTERVENANT");
    assertThat(grantedBody.path("permissions").size()).isEqualTo(2);
    assertThat(
            findPermission(grantedBody.path("permissions"), "person", "person", "CREATE")
                .path("removable")
                .asBoolean())
        .isTrue();
    assertThat(
            findPermission(grantedBody.path("permissions"), "person", "person", "READ")
                .path("removable")
                .asBoolean())
        .isTrue();
    assertThat(grantedBody.path("effectivePermissions").size()).isEqualTo(2);
    assertThat(auditEvents)
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.eventType())
              .isEqualTo(fr.unify.identity.domain.AuditEventType.PERMISSION_MATRIX_UPDATED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details())
              .containsEntry("profile", "INTERVENANT")
              .containsEntry("permission", "person/person/CREATE")
              .containsEntry("change", "GRANTED")
              .containsEntry("before", "false")
              .containsEntry("after", "true");
        });

    JsonNode historyAfterGrant =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix/history")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(historyAfterGrant.path("totalElements").asLong()).isEqualTo(1);
    assertThat(historyAfterGrant.path("totalPages").asInt()).isEqualTo(1);
    JsonNode change = historyAfterGrant.path("items").get(0);
    assertThat(change.path("sequence").asLong()).isEqualTo(1);
    assertThat(change.path("occurredAt").asString()).isEqualTo("2026-12-21T10:15:30.123456Z");
    assertThat(change.path("actor").asString()).isEqualTo(SUBJECT);
    assertThat(change.path("actorFirstName").asString()).isEqualTo("Marie");
    assertThat(change.path("actorLastName").asString()).isEqualTo("Dupont");
    assertThat(change.path("personPseudonym").asString()).isEqualTo("psn-" + PERSON_ID);
    assertThat(change.path("profile").asString()).isEqualTo("INTERVENANT");
    assertThat(change.path("permission").path("module").asString()).isEqualTo("person");
    assertThat(change.path("permission").path("feature").asString()).isEqualTo("person");
    assertThat(change.path("permission").path("action").asString()).isEqualTo("CREATE");
    assertThat(change.path("permission").path("removable").asBoolean()).isTrue();
    assertThat(change.path("grantedBefore").asBoolean()).isFalse();
    assertThat(change.path("grantedAfter").asBoolean()).isTrue();

    EntityExchangeResult<String> revoked =
        client
            .delete()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/READ")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    JsonNode revokedBody = body(revoked);
    assertThat(revokedBody.path("permissions").size()).isEqualTo(1);
    assertThat(
            findPermission(revokedBody.path("permissions"), "person", "person", "CREATE")
                .path("removable")
                .asBoolean())
        .isTrue();
    assertThat(auditEvents).hasSize(2);
    assertThat(auditEvents.get(1).details()).containsEntry("change", "REVOKED");

    JsonNode historyAfterRevoke =
        body(
            client
                .get()
                .uri("/api/v1/permission-matrix/history?page=0&size=20")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(historyAfterRevoke.path("totalElements").asLong()).isEqualTo(2);
    assertThat(historyAfterRevoke.path("items").get(0).path("grantedAfter").asBoolean()).isFalse();
    assertThat(historyAfterRevoke.path("items").get(0).path("occurredAt").asString())
        .isEqualTo("2026-12-21T10:15:30.123456Z");
  }

  @Test
  void mapsBusinessErrorsToStableCodes() {
    EntityExchangeResult<String> protectedAttempt =
        client
            .delete()
            .uri(
                "/api/v1/permission-matrix/profiles/ADMINISTRATEUR/permissions/identity/account/READ")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(protectedAttempt).path("code").asString()).isEqualTo("PROTECTED_PERMISSION");

    EntityExchangeResult<String> unknown =
        client
            .post()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"module": "person", "feature": "person", "action": "DELETE"}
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

    EntityExchangeResult<String> alreadyGranted =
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
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(alreadyGranted).path("code").asString())
        .isEqualTo("PERMISSION_ALREADY_GRANTED");

    EntityExchangeResult<String> notGranted =
        client
            .delete()
            .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/CREATE")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(notGranted).path("code").asString()).isEqualTo("PERMISSION_NOT_GRANTED");

    EntityExchangeResult<String> invalidPage =
        client
            .get()
            .uri("/api/v1/permission-matrix/history?page=-1")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode invalidPageBody = body(invalidPage);
    assertThat(invalidPageBody.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(invalidPageBody.path("details").get(0).path("field").asString()).isEqualTo("page");
    assertThat(invalidPageBody.path("details").get(0).path("code").asString())
        .isEqualTo("OUT_OF_RANGE");
  }

  @Test
  void deniesNonAdministratorOnAllEndpoints() {
    denied = true;

    EntityExchangeResult<String> matrixResponse =
        client
            .get()
            .uri("/api/v1/permission-matrix")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();
    assertThat(body(matrixResponse).path("code").asString()).isEqualTo("ACCESS_DENIED");
    client
        .get()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/effective-permissions")
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .post()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions")
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {"module": "person", "feature": "person", "action": "CREATE"}
            """)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .delete()
        .uri("/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/READ")
        .exchange()
        .expectStatus()
        .isForbidden();
    client.get().uri("/api/v1/permission-matrix/history").exchange().expectStatus().isForbidden();

    assertThat(matrix.permissions(Profile.INTERVENANT)).containsExactly(PERSON_READ);
    assertThat(changes.all()).isEmpty();
    assertThat(auditEvents).isEmpty();
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }

  private static JsonNode findPermission(
      JsonNode permissions, String module, String feature, String action) {
    for (JsonNode permission : permissions) {
      if (permission.path("module").asString().equals(module)
          && permission.path("feature").asString().equals(feature)
          && permission.path("action").asString().equals(action)) {
        return permission;
      }
    }
    throw new AssertionError(
        "Permission introuvable dans la réponse : " + module + "/" + feature + "/" + action);
  }

  private static final class InMemoryMatrix implements PermissionMatrixRepository {

    private final Map<String, Set<Permission>> grants = new HashMap<>();

    void grant(String profile, Permission... permissions) {
      grants.put(profile, new HashSet<>(List.of(permissions)));
    }

    Set<Permission> permissions(String profile) {
      return Set.copyOf(grants.getOrDefault(profile, Set.of()));
    }

    @Override
    public Map<String, Set<Permission>> findPermissionsByProfile(Collection<String> profiles) {
      Map<String, Set<Permission>> result = new HashMap<>();
      for (String profile : profiles) {
        Set<Permission> granted = grants.get(profile);
        if (granted != null) {
          result.put(profile, Set.copyOf(granted));
        }
      }
      return result;
    }

    @Override
    public void add(String profile, Permission permission) {
      grants.computeIfAbsent(profile, ignored -> new HashSet<>()).add(permission);
    }

    @Override
    public void remove(String profile, Permission permission) {
      Set<Permission> granted = grants.get(profile);
      if (granted != null) {
        granted.remove(permission);
      }
    }
  }

  private static final class InMemoryChanges implements PermissionMatrixChangeRepository {

    private final List<PermissionMatrixChange> history = new ArrayList<>();

    List<PermissionMatrixChange> all() {
      return List.copyOf(history);
    }

    @Override
    public PermissionMatrixChange append(PermissionMatrixChange change) {
      PermissionMatrixChange stored = change.withSequence(history.size() + 1L);
      history.add(stored);
      return stored;
    }

    @Override
    public PermissionMatrixChangePage search(int page, int size) {
      List<PermissionMatrixChange> descending =
          history.stream()
              .sorted(Comparator.comparingLong(PermissionMatrixChange::sequence).reversed())
              .toList();
      int from = Math.min(page * size, descending.size());
      int to = Math.min(from + size, descending.size());
      long total = descending.size();
      int totalPages = size == 0 ? 0 : (int) ((total + size - 1) / size);
      return new PermissionMatrixChangePage(
          descending.subList(from, to), page, size, total, totalPages);
    }
  }
}
