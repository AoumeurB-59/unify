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

class SetDefaultDesignSystemThemeUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000311");
  private static final String SUBJECT = "subject-theme-admin";

  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final Map<String, DesignSystemTheme> stored = new LinkedHashMap<>();
  private final List<String> setDefaultCalls = new ArrayList<>();
  private final List<String> lookups = new ArrayList<>();
  private boolean authorized = true;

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
          setDefaultCalls.add(key);
          stored.replaceAll(
              (storedKey, theme) -> !theme.isDefault() ? theme : withoutDefault(theme));
          stored.computeIfPresent(key, (storedKey, theme) -> withDefault(theme));
        }

        @Override
        public boolean deleteByKey(String key) {
          return stored.remove(key) != null;
        }
      };

  private final SetDefaultDesignSystemThemeUseCase useCase =
      new SetDefaultDesignSystemThemeUseCase(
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
    setDefaultCalls.clear();
    lookups.clear();
    requiredPermissions.clear();
    authorized = true;
    accounts.add(
        UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.ADMINISTRATEUR)).acceptInvitation());
    stored.put(
        "papier-encre", new DesignSystemTheme("papier-encre", "Papier & Encre", true, true, "{}"));
    stored.put("ocean", new DesignSystemTheme("ocean", "Océan", true, false, "{}"));
    stored.put("importe", new DesignSystemTheme("importe", "Importé", false, false, "{}"));
  }

  @Test
  void designatesAnotherThemeAsUniqueDefaultAndAuditsTheChange() {
    useCase.setDefaultTheme("importe");

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(setDefaultCalls).containsExactly("importe");
    assertThat(stored.get("papier-encre").isDefault()).isFalse();
    assertThat(stored.get("ocean").isDefault()).isFalse();
    assertThat(stored.get("importe").isDefault()).isTrue();
    assertThat(auditLog.events()).hasSize(1);
    AuditEvent event = auditLog.events().getFirst();
    assertThat(event.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_DEFAULT_THEME_CHANGED);
    assertThat(event.actor()).isEqualTo(SUBJECT);
    assertThat(event.personId()).isEqualTo(PERSON_ID);
    assertThat(event.details())
        .containsEntry("fromThemeKey", "papier-encre")
        .containsEntry("toThemeKey", "importe");
  }

  @Test
  void isIdempotentWhenThemeIsAlreadyDefaultWithoutWritesOrAudit() {
    useCase.setDefaultTheme("papier-encre");

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(setDefaultCalls).isEmpty();
    assertThat(stored.get("papier-encre").isDefault()).isTrue();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void checksAuthorizationBeforeLookingUpTheTheme() {
    authorized = false;

    assertThatThrownBy(() -> useCase.setDefaultTheme("papier-encre"))
        .isInstanceOf(AccessDeniedException.class);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(lookups).isEmpty();
    assertThat(setDefaultCalls).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsAnUnknownThemeWithoutWritesOrAudit() {
    assertThatThrownBy(() -> useCase.setDefaultTheme("inconnu"))
        .isInstanceOf(DesignSystemThemeNotFoundException.class)
        .hasMessageContaining("inconnu");

    assertThat(setDefaultCalls).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(stored.get("papier-encre").isDefault()).isTrue();
  }

  @Test
  void recordsAnEmptyFromThemeKeyWhenNoThemeWasDefault() {
    stored.replaceAll((key, theme) -> withoutDefault(theme));

    useCase.setDefaultTheme("ocean");

    assertThat(stored.get("ocean").isDefault()).isTrue();
    assertThat(auditLog.events()).hasSize(1);
    Map<String, String> details = auditLog.events().getFirst().details();
    assertThat(details).containsEntry("fromThemeKey", "").containsEntry("toThemeKey", "ocean");
  }

  private static DesignSystemTheme withoutDefault(DesignSystemTheme theme) {
    return new DesignSystemTheme(
        theme.key(), theme.label(), theme.builtIn(), false, theme.config());
  }

  private static DesignSystemTheme withDefault(DesignSystemTheme theme) {
    return new DesignSystemTheme(theme.key(), theme.label(), theme.builtIn(), true, theme.config());
  }
}
