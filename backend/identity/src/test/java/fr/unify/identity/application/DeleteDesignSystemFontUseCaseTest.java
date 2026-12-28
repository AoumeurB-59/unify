package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.DesignSystemFont;
import fr.unify.identity.domain.DesignSystemFontFile;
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

class DeleteDesignSystemFontUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000412");
  private static final String SUBJECT = "subject-font-admin";
  private static final String SHA256 =
      "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final Map<String, DesignSystemFont> stored = new LinkedHashMap<>();
  private final List<String> lookups = new ArrayList<>();
  private boolean authorized = true;
  private boolean referencedByTheme;
  private boolean deleteReportsRowRemoved = true;

  private final DesignSystemFontRepository fonts =
      new DesignSystemFontRepository() {
        @Override
        public List<DesignSystemFont> findAll() {
          return List.copyOf(stored.values());
        }

        @Override
        public Optional<DesignSystemFont> findByKey(String key) {
          lookups.add(key);
          return Optional.ofNullable(stored.get(key));
        }

        @Override
        public Optional<DesignSystemFontFile> findFileByKey(String key) {
          return Optional.empty();
        }

        @Override
        public boolean existsByKey(String key) {
          return stored.containsKey(key);
        }

        @Override
        public boolean existsByLabelIgnoreCase(String label) {
          return stored.values().stream().anyMatch(font -> font.label().equalsIgnoreCase(label));
        }

        @Override
        public void save(DesignSystemFont font, byte[] content) {
          stored.put(font.key(), font);
        }

        @Override
        public boolean deleteByKey(String key) {
          if (!deleteReportsRowRemoved) {
            return false;
          }
          return stored.remove(key) != null;
        }
      };

  private final DesignSystemThemeRepository themes =
      new DesignSystemThemeRepository() {
        @Override
        public List<fr.unify.identity.domain.DesignSystemTheme> findAll() {
          return List.of();
        }

        @Override
        public Optional<fr.unify.identity.domain.DesignSystemTheme> findByKey(String key) {
          return Optional.empty();
        }

        @Override
        public Optional<fr.unify.identity.domain.DesignSystemTheme> findDefault() {
          return Optional.empty();
        }

        @Override
        public boolean existsByLabelIgnoreCase(String label) {
          return false;
        }

        @Override
        public boolean referencesFontKey(String fontKey) {
          return referencedByTheme;
        }

        @Override
        public void save(fr.unify.identity.domain.DesignSystemTheme theme) {}

        @Override
        public void setDefault(String key) {}

        @Override
        public boolean deleteByKey(String key) {
          return false;
        }
      };

  private final DeleteDesignSystemFontUseCase useCase =
      new DeleteDesignSystemFontUseCase(
          fonts,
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
    referencedByTheme = false;
    deleteReportsRowRemoved = true;
    accounts.add(
        UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.ADMINISTRATEUR)).acceptInvitation());
    stored.put("manrope", new DesignSystemFont("manrope", "Manrope", "latin", SHA256, 4));
  }

  @Test
  void deletesAnUnusedImportedFontAndAuditsIt() {
    useCase.deleteFont("manrope");

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored).doesNotContainKey("manrope");
    assertThat(auditLog.events()).hasSize(1);
    AuditEvent event = auditLog.events().getFirst();
    assertThat(event.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_FONT_DELETED);
    assertThat(event.actor()).isEqualTo(SUBJECT);
    assertThat(event.personId()).isEqualTo(PERSON_ID);
    assertThat(event.details())
        .containsEntry("fontKey", "manrope")
        .containsEntry("label", "Manrope")
        .containsEntry("category", "latin");
  }

  @Test
  void rejectsABuiltInFontWithoutLookingItUpOrAuditing() {
    assertThatThrownBy(() -> useCase.deleteFont("geist"))
        .isInstanceOf(FontBuiltInException.class)
        .hasMessageContaining("geist");

    assertThat(lookups).isEmpty();
    assertThat(stored).containsKey("manrope");
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsAnUnknownFontWithoutAudit() {
    assertThatThrownBy(() -> useCase.deleteFont("inconnu"))
        .isInstanceOf(FontNotFoundException.class)
        .hasMessageContaining("inconnu");

    assertThat(stored).containsKey("manrope");
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsAFontReferencedByAThemeWithoutDeletingOrAuditing() {
    referencedByTheme = true;

    assertThatThrownBy(() -> useCase.deleteFont("manrope"))
        .isInstanceOf(FontInUseException.class)
        .hasMessageContaining("manrope");

    assertThat(stored).containsKey("manrope");
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void checksAuthorizationBeforeLookingUpTheFont() {
    authorized = false;

    assertThatThrownBy(() -> useCase.deleteFont("manrope"))
        .isInstanceOf(AccessDeniedException.class);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(lookups).isEmpty();
    assertThat(stored).containsKey("manrope");
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void reportsNotFoundWhenTheRowDisappearsBeforeDeletion() {
    deleteReportsRowRemoved = false;

    assertThatThrownBy(() -> useCase.deleteFont("manrope"))
        .isInstanceOf(FontNotFoundException.class);
    assertThat(auditLog.events()).isEmpty();
  }
}
