package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.DesignSystemTheme;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ImportDesignSystemThemeUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000301");
  private static final String SUBJECT = "subject-theme-admin";

  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final List<DesignSystemTheme> saved = new ArrayList<>();
  private boolean labelExists;
  private boolean authorized = true;
  private int parseCalls;
  private DesignSystemThemeImportPayload payload =
      new DesignSystemThemeImportPayload(
          "  Océan Perso  ", "{\"shape\":{\"radius\":1}}", List.of());

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();

  private final DesignSystemThemeRepository themes =
      new DesignSystemThemeRepository() {
        @Override
        public List<DesignSystemTheme> findAll() {
          return List.copyOf(saved);
        }

        @Override
        public Optional<DesignSystemTheme> findByKey(String key) {
          return saved.stream().filter(theme -> theme.key().equals(key)).findFirst();
        }

        @Override
        public Optional<DesignSystemTheme> findDefault() {
          return saved.stream().filter(DesignSystemTheme::isDefault).findFirst();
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
          saved.add(theme);
        }

        @Override
        public void setDefault(String key) {
          throw new AssertionError("l'import ne doit pas désigner de thème par défaut");
        }

        @Override
        public boolean deleteByKey(String key) {
          throw new AssertionError("l'import ne doit pas supprimer de thème");
        }
      };

  private final DesignSystemThemeImportParser parser =
      rawBody -> {
        parseCalls++;
        return payload;
      };

  private final ImportDesignSystemThemeUseCase useCase =
      new ImportDesignSystemThemeUseCase(
          themes,
          parser,
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new AccessDeniedException("refus");
            }
          },
          () -> Optional.of(SUBJECT),
          accounts,
          auditLog);

  ImportDesignSystemThemeUseCaseTest() {
    accounts.add(
        UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.ADMINISTRATEUR)).acceptInvitation());
  }

  @Test
  void importsAThemeSavesItAndRecordsAuditWithActorAndPerson() {
    DesignSystemTheme theme = useCase.importTheme("{\"label\":\"x\",\"config\":{}}");

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(parseCalls).isEqualTo(1);
    assertThat(theme.key()).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    assertThat(theme.label()).isEqualTo("Océan Perso");
    assertThat(theme.builtIn()).isFalse();
    assertThat(theme.isDefault()).isFalse();
    assertThat(theme.config()).isEqualTo("{\"shape\":{\"radius\":1}}");
    assertThat(saved).containsExactly(theme);
    assertThat(auditLog.events()).hasSize(1);
    AuditEvent event = auditLog.events().getFirst();
    assertThat(event.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_THEME_IMPORTED);
    assertThat(event.actor()).isEqualTo(SUBJECT);
    assertThat(event.personId()).isEqualTo(PERSON_ID);
    assertThat(event.details())
        .containsEntry("themeKey", theme.key())
        .containsEntry("label", "Océan Perso");
  }

  @Test
  void checksAuthorizationBeforeParsingOrValidating() {
    authorized = false;
    payload = new DesignSystemThemeImportPayload(null, null, List.of());

    assertThatThrownBy(() -> useCase.importTheme("corps invalide"))
        .isInstanceOf(AccessDeniedException.class);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(parseCalls).isZero();
    assertThat(saved).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsBlankAndTooLongLabels() {
    payload = new DesignSystemThemeImportPayload("   ", "{}", List.of());

    assertThatThrownBy(() -> useCase.importTheme("{}"))
        .isInstanceOfSatisfying(
            DesignSystemThemeValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new DesignSystemThemeFieldError(
                            DesignSystemThemeFieldError.LABEL,
                            DesignSystemThemeFieldError.REQUIRED)));

    payload = new DesignSystemThemeImportPayload("a".repeat(101), "{}", List.of());

    assertThatThrownBy(() -> useCase.importTheme("{}"))
        .isInstanceOfSatisfying(
            DesignSystemThemeValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new DesignSystemThemeFieldError(
                            DesignSystemThemeFieldError.LABEL,
                            DesignSystemThemeFieldError.TOO_LONG)));

    assertThat(saved).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void accumulatesLabelAndConfigurationErrors() {
    payload =
        new DesignSystemThemeImportPayload(
            " ",
            null,
            List.of(
                new DesignSystemThemeFieldError(
                    DesignSystemThemeFieldError.CONFIG,
                    DesignSystemThemeFieldError.INVALID_THEME_CONFIG)));

    assertThatThrownBy(() -> useCase.importTheme("{}"))
        .isInstanceOfSatisfying(
            DesignSystemThemeValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new DesignSystemThemeFieldError(
                            DesignSystemThemeFieldError.LABEL,
                            DesignSystemThemeFieldError.REQUIRED),
                        new DesignSystemThemeFieldError(
                            DesignSystemThemeFieldError.CONFIG,
                            DesignSystemThemeFieldError.INVALID_THEME_CONFIG)));
    assertThat(saved).isEmpty();
  }

  @Test
  void rejectsDuplicateLabelCaseInsensitivelyWithoutSavingOrAuditing() {
    labelExists = true;

    assertThatThrownBy(() -> useCase.importTheme("{}"))
        .isInstanceOf(ThemeLabelAlreadyExistsException.class);

    assertThat(saved).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void acceptsALabelAtTheMaximumLengthAndTrimsIt() {
    payload = new DesignSystemThemeImportPayload("  " + "b".repeat(100) + "  ", "{}", List.of());

    DesignSystemTheme theme = useCase.importTheme("{}");

    assertThat(theme.label()).hasSize(100);
  }
}
