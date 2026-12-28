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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DeleteDesignSystemThemeUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000312");
  private static final String SUBJECT = "subject-theme-admin";

  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final Map<String, DesignSystemTheme> stored = new LinkedHashMap<>();
  private final List<String> lookups = new ArrayList<>();
  private boolean authorized = true;
  private boolean deleteReportsRowRemoved = true;

  private final DesignSystemThemeRepository themes =
      new DesignSystemThemeRepository() {
        @Override
        public List<DesignSystemTheme> findAll() {
          return List.copyOf(stored.values());
        }

        @Override
        public Optional<DesignSystemTheme> findByKey(String key) {
          lookups.add(key);
          return Optional.ofNullable(stored.get(key));
        }

        @Override
        public Optional<DesignSystemTheme> findDefault() {
          return stored.values().stream().filter(DesignSystemTheme::isDefault).findFirst();
        }

        @Override
        public boolean existsByLabelIgnoreCase(String label) {
          return stored.values().stream().anyMatch(theme -> theme.label().equalsIgnoreCase(label));
        }

        @Override
        public boolean referencesFontKey(String fontKey) {
          return false;
        }

        @Override
        public void save(DesignSystemTheme theme) {
          stored.put(theme.key(), theme);
        }

        @Override
        public void setDefault(String key) {
          stored.replaceAll(
              (storedKey, theme) -> !theme.isDefault() ? theme : withoutDefault(theme));
          stored.computeIfPresent(key, (storedKey, theme) -> withDefault(theme));
        }

        @Override
        public boolean deleteByKey(String key) {
          if (!deleteReportsRowRemoved) {
            return false;
          }
          return stored.remove(key) != null;
        }
      };

  private final DeleteDesignSystemThemeUseCase useCase =
      new DeleteDesignSystemThemeUseCase(
          themes,
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new AccessDeniedException("refus");
            }
          },
          () -> Optional.of(SUBJECT),
          accounts,
          auditLog);

  @BeforeEach
  void setUp() {
    stored.clear();
    lookups.clear();
    requiredPermissions.clear();
    authorized = true;
    deleteReportsRowRemoved = true;
    accounts.add(
        UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.ADMINISTRATEUR)).acceptInvitation());
    stored.put(
        "papier-encre", new DesignSystemTheme("papier-encre", "Papier & Encre", true, false, "{}"));
    stored.put("ocean", new DesignSystemTheme("ocean", "Océan", true, false, "{}"));
    stored.put("importe", new DesignSystemTheme("importe", "Thème importé", false, false, "{}"));
    stored.put(
        "importe-defaut",
        new DesignSystemTheme("importe-defaut", "Importé par défaut", false, true, "{}"));
  }

  @Test
  void deletesAnImportedNonDefaultThemeAndAuditsIt() {
    useCase.deleteTheme("importe");

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored).doesNotContainKey("importe");
    assertThat(auditLog.events()).hasSize(1);
    AuditEvent event = auditLog.events().getFirst();
    assertThat(event.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_THEME_DELETED);
    assertThat(event.actor()).isEqualTo(SUBJECT);
    assertThat(event.personId()).isEqualTo(PERSON_ID);
    assertThat(event.details())
        .containsEntry("themeKey", "importe")
        .containsEntry("label", "Thème importé");
  }

  @Test
  void deletesABuiltInNonDefaultThemeAndAuditsIt() {
    useCase.deleteTheme("ocean");

    assertThat(stored).doesNotContainKey("ocean");
    assertThat(stored).containsKey("papier-encre");
    assertThat(auditLog.events()).hasSize(1);
    AuditEvent event = auditLog.events().getFirst();
    assertThat(event.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_THEME_DELETED);
    assertThat(event.details()).containsEntry("themeKey", "ocean").containsEntry("label", "Océan");
  }

  @Test
  void rejectsTheDefaultThemeEvenWhenItIsBuiltIn() {
    stored.put(
        "papier-encre", new DesignSystemTheme("papier-encre", "Papier & Encre", true, true, "{}"));
    stored.replaceAll((key, theme) -> key.equals("importe-defaut") ? withoutDefault(theme) : theme);

    assertThatThrownBy(() -> useCase.deleteTheme("papier-encre"))
        .isInstanceOf(ThemeDefaultException.class)
        .hasMessageContaining("papier-encre");

    assertThat(stored).containsKey("papier-encre");
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsTheDefaultThemeEvenWhenItIsImported() {
    assertThatThrownBy(() -> useCase.deleteTheme("importe-defaut"))
        .isInstanceOf(ThemeDefaultException.class)
        .hasMessageContaining("importe-defaut");

    assertThat(stored).containsKey("importe-defaut");
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsAnUnknownThemeWithoutAudit() {
    assertThatThrownBy(() -> useCase.deleteTheme("inconnu"))
        .isInstanceOf(DesignSystemThemeNotFoundException.class)
        .hasMessageContaining("inconnu");

    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void checksAuthorizationBeforeLookingUpTheTheme() {
    authorized = false;

    assertThatThrownBy(() -> useCase.deleteTheme("importe"))
        .isInstanceOf(AccessDeniedException.class);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(lookups).isEmpty();
    assertThat(stored).containsKey("importe");
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void reportsNotFoundWhenTheRowDisappearsBeforeDeletion() {
    deleteReportsRowRemoved = false;

    assertThatThrownBy(() -> useCase.deleteTheme("importe"))
        .isInstanceOf(DesignSystemThemeNotFoundException.class);
    assertThat(auditLog.events()).isEmpty();
  }

  private static DesignSystemTheme withoutDefault(DesignSystemTheme theme) {
    return new DesignSystemTheme(
        theme.key(), theme.label(), theme.builtIn(), false, theme.config());
  }

  private static DesignSystemTheme withDefault(DesignSystemTheme theme) {
    return new DesignSystemTheme(theme.key(), theme.label(), theme.builtIn(), true, theme.config());
  }
}
