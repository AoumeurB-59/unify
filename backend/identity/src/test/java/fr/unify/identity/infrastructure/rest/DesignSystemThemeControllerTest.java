package fr.unify.identity.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.DeleteDesignSystemThemeUseCase;
import fr.unify.identity.application.DesignSystemFontRepository;
import fr.unify.identity.application.DesignSystemThemeFieldError;
import fr.unify.identity.application.DesignSystemThemeImportPayload;
import fr.unify.identity.application.DesignSystemThemeRepository;
import fr.unify.identity.application.ImportDesignSystemThemeUseCase;
import fr.unify.identity.application.ListDesignSystemFontsUseCase;
import fr.unify.identity.application.ListDesignSystemThemesUseCase;
import fr.unify.identity.application.SetDefaultDesignSystemThemeUseCase;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.DesignSystemTheme;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.infrastructure.rest.ApiExceptionHandler;
import java.util.ArrayList;
import java.util.List;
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

class DesignSystemThemeControllerTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000901");
  private static final String SUBJECT = "subject-theme-admin";

  private final JsonMapper json = JsonMapper.builder().build();
  private final List<DesignSystemTheme> stored = new ArrayList<>();
  private final List<AuditEvent> auditEvents = new ArrayList<>();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private boolean denied;
  private boolean labelExists;
  private DesignSystemThemeImportPayload payload =
      new DesignSystemThemeImportPayload(
          "Thème perso", "{\"schemaVersion\":1,\"shape\":{\"radius\":1}}", List.of());
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    stored.add(new DesignSystemTheme("papier-encre", "Papier & Encre", true, true, "{}"));
    stored.add(
        new DesignSystemTheme(
            "ocean",
            "Océan",
            true,
            false,
            """
            {"schemaVersion": 1, "shape": {"radius": 0.5}}
            """));
    stored.add(
        new DesignSystemTheme(
            "zzz",
            "Thème importé",
            false,
            false,
            """
            {"schemaVersion": 1, "shape": {"radius": 1}}
            """));
    DesignSystemThemeRepository repository =
        new DesignSystemThemeRepository() {
          @Override
          public List<DesignSystemTheme> findAll() {
            return List.copyOf(stored);
          }

          @Override
          public Optional<DesignSystemTheme> findByKey(String key) {
            return stored.stream().filter(theme -> theme.key().equals(key)).findFirst();
          }

          @Override
          public Optional<DesignSystemTheme> findDefault() {
            return stored.stream().filter(DesignSystemTheme::isDefault).findFirst();
          }

          @Override
          public boolean existsByLabelIgnoreCase(String label) {
            return labelExists;
          }

          @Override
          public boolean referencesFontKey(String fontKey) {
            return false;
          }

          @Override
          public void save(DesignSystemTheme theme) {
            stored.add(theme);
          }

          @Override
          public void setDefault(String key) {
            for (int index = 0; index < stored.size(); index++) {
              DesignSystemTheme theme = stored.get(index);
              stored.set(index, withDefault(theme, theme.key().equals(key)));
            }
          }

          @Override
          public boolean deleteByKey(String key) {
            return stored.removeIf(theme -> theme.key().equals(key));
          }
        };
    var authorization =
        (AuthorizationPort)
            permission -> {
              requiredPermissions.add(permission);
              if (denied) {
                throw new AccessDeniedException("refus");
              }
            };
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
    ListDesignSystemThemesUseCase listUseCase =
        new ListDesignSystemThemesUseCase(repository, authorization);
    DesignSystemFontRepository fontRepository =
        new DesignSystemFontRepository() {
          @Override
          public List<fr.unify.identity.domain.DesignSystemFont> findAll() {
            return List.of();
          }

          @Override
          public Optional<fr.unify.identity.domain.DesignSystemFont> findByKey(String key) {
            return Optional.empty();
          }

          @Override
          public Optional<fr.unify.identity.domain.DesignSystemFontFile> findFileByKey(String key) {
            return Optional.empty();
          }

          @Override
          public boolean existsByKey(String key) {
            return false;
          }

          @Override
          public boolean existsByLabelIgnoreCase(String label) {
            return false;
          }

          @Override
          public void save(fr.unify.identity.domain.DesignSystemFont font, byte[] content) {
            throw new AssertionError("aucun enregistrement de police attendu");
          }

          @Override
          public boolean deleteByKey(String key) {
            return false;
          }
        };
    ListDesignSystemFontsUseCase listFontsUseCase =
        new ListDesignSystemFontsUseCase(fontRepository, authorization);
    ImportDesignSystemThemeUseCase importUseCase =
        new ImportDesignSystemThemeUseCase(
            repository,
            rawBody -> payload,
            authorization,
            () -> Optional.of(SUBJECT),
            accounts,
            recorder);
    SetDefaultDesignSystemThemeUseCase setDefaultUseCase =
        new SetDefaultDesignSystemThemeUseCase(
            repository, authorization, () -> Optional.of(SUBJECT), accounts, recorder);
    DeleteDesignSystemThemeUseCase deleteUseCase =
        new DeleteDesignSystemThemeUseCase(
            repository, authorization, () -> Optional.of(SUBJECT), accounts, recorder);
    client =
        RestTestClient.bindToController(
                new DesignSystemThemeController(
                    listUseCase, listFontsUseCase, importUseCase, setDefaultUseCase, deleteUseCase))
            .configureServer(builder ->
                builder.setControllerAdvice(
                    new IdentityExceptionHandler(), new ApiExceptionHandler()))
            .build();
  }

  @Test
  void returnsThePublicCatalogWithConfigAsJsonObject() {
    ResponseEntityCapture response = exchangeGet("/api/v1/design-system/catalog", null, 200);

    assertThat(response.contentType()).contains("application/json");
    JsonNode body = response.body();
    assertThat(body.path("defaultThemeKey").asString()).isEqualTo("papier-encre");
    JsonNode themes = body.path("themes");
    assertThat(themes.size()).isEqualTo(3);
    assertThat(themes.get(0).path("key").asString()).isEqualTo("ocean");
    assertThat(themes.get(0).path("label").asString()).isEqualTo("Océan");
    assertThat(themes.get(0).path("builtIn").asBoolean()).isTrue();
    assertThat(themes.get(0).path("isDefault").asBoolean()).isFalse();
    assertThat(themes.get(0).path("config").isObject()).isTrue();
    assertThat(themes.get(0).path("config").path("shape").path("radius").asDouble()).isEqualTo(0.5);
    assertThat(themes.get(1).path("key").asString()).isEqualTo("papier-encre");
    assertThat(themes.get(1).path("isDefault").asBoolean()).isTrue();
    assertThat(themes.get(1).path("config").isObject()).isTrue();
    assertThat(themes.get(1).path("config").size()).isZero();
    assertThat(themes.get(2).path("key").asString()).isEqualTo("zzz");
    assertThat(themes.get(2).path("builtIn").asBoolean()).isFalse();
    assertThat(themes.get(2).path("config").path("schemaVersion").asInt()).isEqualTo(1);
    assertThat(requiredPermissions).isEmpty();
  }

  @Test
  void listsAdministrationThemesAsAnArrayWithReadPermission() {
    ResponseEntityCapture response = exchangeGet("/api/v1/design-system/themes", null, 200);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_READ);
    JsonNode body = response.body();
    assertThat(body.isArray()).isTrue();
    assertThat(body.size()).isEqualTo(3);
    assertThat(body.get(0).path("key").asString()).isEqualTo("ocean");
    assertThat(body.get(2).path("key").asString()).isEqualTo("zzz");
  }

  @Test
  void returnsAccessDeniedWhenAdministrationListIsForbidden() {
    denied = true;

    ResponseEntityCapture response = exchangeGet("/api/v1/design-system/themes", null, 403);

    assertThat(response.body().path("code").asString()).isEqualTo("ACCESS_DENIED");
  }

  @Test
  void importsAThemeWithCreatedStatus() {
    EntityExchangeResult<String> result =
        client
            .post()
            .uri("/api/v1/design-system/themes")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"label\":\"Thème perso\",\"config\":{\"schemaVersion\":1}}")
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    JsonNode body = json.readTree(result.getResponseBody());
    assertThat(body.path("label").asString()).isEqualTo("Thème perso");
    assertThat(body.path("key").asString()).isNotBlank();
    assertThat(body.path("builtIn").asBoolean()).isFalse();
    assertThat(body.path("isDefault").asBoolean()).isFalse();
    assertThat(body.path("config").path("shape").path("radius").asDouble()).isEqualTo(1.0);
    assertThat(stored).hasSize(4);
    assertThat(auditEvents).hasSize(1);
    assertThat(auditEvents.getFirst().details())
        .containsEntry("themeKey", body.path("key").asString())
        .containsEntry("label", "Thème perso");
  }

  @Test
  void returnsValidationErrorsForInvalidImport() {
    payload =
        new DesignSystemThemeImportPayload(
            "x".repeat(101),
            null,
            List.of(
                new DesignSystemThemeFieldError(
                    DesignSystemThemeFieldError.CONFIG,
                    DesignSystemThemeFieldError.INVALID_THEME_CONFIG)));

    EntityExchangeResult<String> result =
        client
            .post()
            .uri("/api/v1/design-system/themes")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = json.readTree(result.getResponseBody());
    assertThat(body.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body.path("details").get(0).path("field").asString()).isEqualTo("label");
    assertThat(body.path("details").get(0).path("code").asString()).isEqualTo("TOO_LONG");
    assertThat(body.path("details").get(1).path("field").asString()).isEqualTo("config");
    assertThat(body.path("details").get(1).path("code").asString())
        .isEqualTo("INVALID_THEME_CONFIG");
  }

  @Test
  void returnsConflictForDuplicateLabel() {
    labelExists = true;

    EntityExchangeResult<String> result =
        client
            .post()
            .uri("/api/v1/design-system/themes")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"label\":\"Océan\",\"config\":{}}")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(result.getResponseBody()).path("code").asString())
        .isEqualTo("THEME_LABEL_ALREADY_EXISTS");
  }

  @Test
  void checksAuthorizationBeforeValidatingTheImportBody() {
    denied = true;
    payload = new DesignSystemThemeImportPayload(null, null, List.of());

    EntityExchangeResult<String> result =
        client
            .post()
            .uri("/api/v1/design-system/themes")
            .contentType(MediaType.TEXT_PLAIN)
            .body("corps invalide")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(result.getResponseBody()).path("code").asString())
        .isEqualTo("ACCESS_DENIED");
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
  }

  @Test
  void setsAnotherThemeDefaultWithNoContentAndAuditsTheChange() {
    client
        .put()
        .uri("/api/v1/design-system/themes/ocean/default")
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored)
        .filteredOn(DesignSystemTheme::isDefault)
        .extracting(DesignSystemTheme::key)
        .containsExactly("ocean");
    assertThat(auditEvents).hasSize(1);
    AuditEvent event = auditEvents.getFirst();
    assertThat(event.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_DEFAULT_THEME_CHANGED);
    assertThat(event.actor()).isEqualTo(SUBJECT);
    assertThat(event.personId()).isEqualTo(PERSON_ID);
    assertThat(event.details())
        .containsEntry("fromThemeKey", "papier-encre")
        .containsEntry("toThemeKey", "ocean");
  }

  @Test
  void keepsTheDefaultThemeIdempotentlyWithoutAudit() {
    client
        .put()
        .uri("/api/v1/design-system/themes/papier-encre/default")
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored)
        .filteredOn(DesignSystemTheme::isDefault)
        .extracting(DesignSystemTheme::key)
        .containsExactly("papier-encre");
    assertThat(auditEvents).isEmpty();
  }

  @Test
  void returnsNotFoundWhenSettingAnUnknownThemeDefault() {
    EntityExchangeResult<String> result =
        client
            .put()
            .uri("/api/v1/design-system/themes/inconnu/default")
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(result.getResponseBody()).path("code").asString())
        .isEqualTo("DESIGN_SYSTEM_THEME_NOT_FOUND");
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored)
        .filteredOn(DesignSystemTheme::isDefault)
        .extracting(DesignSystemTheme::key)
        .containsExactly("papier-encre");
    assertThat(auditEvents).isEmpty();
  }

  @Test
  void returnsAccessDeniedWhenSettingDefaultWithoutPermission() {
    denied = true;

    EntityExchangeResult<String> result =
        client
            .put()
            .uri("/api/v1/design-system/themes/ocean/default")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(result.getResponseBody()).path("code").asString())
        .isEqualTo("ACCESS_DENIED");
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored)
        .filteredOn(DesignSystemTheme::isDefault)
        .extracting(DesignSystemTheme::key)
        .containsExactly("papier-encre");
    assertThat(auditEvents).isEmpty();
  }

  @Test
  void deletesAnImportedThemeWithNoContentAndAuditsTheDeletion() {
    client.delete().uri("/api/v1/design-system/themes/zzz").exchange().expectStatus().isNoContent();

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored).extracting(DesignSystemTheme::key).containsExactly("papier-encre", "ocean");
    assertThat(auditEvents).hasSize(1);
    AuditEvent event = auditEvents.getFirst();
    assertThat(event.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_THEME_DELETED);
    assertThat(event.actor()).isEqualTo(SUBJECT);
    assertThat(event.personId()).isEqualTo(PERSON_ID);
    assertThat(event.details())
        .containsEntry("themeKey", "zzz")
        .containsEntry("label", "Thème importé");
  }

  @Test
  void deletesABuiltInNonDefaultThemeWithNoContentAndAuditsTheDeletion() {
    client
        .delete()
        .uri("/api/v1/design-system/themes/ocean")
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored).extracting(DesignSystemTheme::key).containsExactly("papier-encre", "zzz");
    assertThat(auditEvents).hasSize(1);
    AuditEvent event = auditEvents.getFirst();
    assertThat(event.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_THEME_DELETED);
    assertThat(event.actor()).isEqualTo(SUBJECT);
    assertThat(event.personId()).isEqualTo(PERSON_ID);
    assertThat(event.details()).containsEntry("themeKey", "ocean").containsEntry("label", "Océan");
  }

  @Test
  void refusesToDeleteTheBuiltInDefaultThemeWithThemeDefaultCode() {
    EntityExchangeResult<String> result =
        client
            .delete()
            .uri("/api/v1/design-system/themes/papier-encre")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(result.getResponseBody()).path("code").asString())
        .isEqualTo("THEME_DEFAULT");
    assertThat(stored)
        .extracting(DesignSystemTheme::key)
        .containsExactly("papier-encre", "ocean", "zzz");
    assertThat(auditEvents).isEmpty();
  }

  @Test
  void refusesToDeleteTheDefaultTheme() {
    client
        .put()
        .uri("/api/v1/design-system/themes/zzz/default")
        .exchange()
        .expectStatus()
        .isNoContent();
    auditEvents.clear();

    EntityExchangeResult<String> result =
        client
            .delete()
            .uri("/api/v1/design-system/themes/zzz")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(result.getResponseBody()).path("code").asString())
        .isEqualTo("THEME_DEFAULT");
    assertThat(stored)
        .extracting(DesignSystemTheme::key)
        .containsExactly("papier-encre", "ocean", "zzz");
    assertThat(auditEvents).isEmpty();
  }

  @Test
  void returnsNotFoundWhenDeletingAnUnknownTheme() {
    EntityExchangeResult<String> result =
        client
            .delete()
            .uri("/api/v1/design-system/themes/inconnu")
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(result.getResponseBody()).path("code").asString())
        .isEqualTo("DESIGN_SYSTEM_THEME_NOT_FOUND");
    assertThat(auditEvents).isEmpty();
  }

  @Test
  void returnsAccessDeniedWhenDeletingWithoutPermission() {
    denied = true;

    EntityExchangeResult<String> result =
        client
            .delete()
            .uri("/api/v1/design-system/themes/zzz")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(result.getResponseBody()).path("code").asString())
        .isEqualTo("ACCESS_DENIED");
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored).anyMatch(theme -> theme.key().equals("zzz"));
    assertThat(auditEvents).isEmpty();
  }

  private static DesignSystemTheme withDefault(DesignSystemTheme theme, boolean isDefault) {
    return new DesignSystemTheme(
        theme.key(), theme.label(), theme.builtIn(), isDefault, theme.config());
  }

  private ResponseEntityCapture exchangeGet(String uri, String token, int expectedStatus) {
    var request = client.get().uri(uri);
    if (token != null) {
      request = request.header("Authorization", "Bearer " + token);
    }
    EntityExchangeResult<String> result =
        request
            .exchange()
            .expectStatus()
            .isEqualTo(expectedStatus)
            .expectBody(String.class)
            .returnResult();
    String contentType = result.getResponseHeaders().getFirst("Content-Type");
    return new ResponseEntityCapture(json.readTree(result.getResponseBody()), contentType);
  }

  private record ResponseEntityCapture(JsonNode body, String contentType) {}
}
