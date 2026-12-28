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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ImportDesignSystemFontUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000401");
  private static final String SUBJECT = "subject-font-admin";
  private static final byte[] SAMPLE_CONTENT = "wOF2".getBytes(StandardCharsets.ISO_8859_1);
  private static final String SAMPLE_SHA256 =
      "78636849015e5d2ab5689e3f2aff050a589cbede7b789470076f450f03acb2bb";

  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final List<DesignSystemFont> stored = new ArrayList<>();
  private byte[] storedContent;
  private boolean authorized = true;
  private boolean keyExists;
  private boolean labelExists;
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();

  private final DesignSystemFontRepository fonts =
      new DesignSystemFontRepository() {
        @Override
        public List<DesignSystemFont> findAll() {
          return List.copyOf(stored);
        }

        @Override
        public Optional<DesignSystemFont> findByKey(String key) {
          return stored.stream().filter(font -> font.key().equals(key)).findFirst();
        }

        @Override
        public Optional<DesignSystemFontFile> findFileByKey(String key) {
          return Optional.empty();
        }

        @Override
        public boolean existsByKey(String key) {
          return keyExists;
        }

        @Override
        public boolean existsByLabelIgnoreCase(String label) {
          return labelExists;
        }

        @Override
        public void save(DesignSystemFont font, byte[] content) {
          stored.add(font);
          storedContent = content.clone();
        }

        @Override
        public boolean deleteByKey(String key) {
          return stored.removeIf(font -> font.key().equals(key));
        }
      };

  private final ImportDesignSystemFontUseCase useCase =
      new ImportDesignSystemFontUseCase(
          fonts,
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new AccessDeniedException("refus");
            }
          },
          () -> Optional.of(SUBJECT),
          accounts,
          auditLog);

  ImportDesignSystemFontUseCaseTest() {
    accounts.add(
        UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.ADMINISTRATEUR)).acceptInvitation());
  }

  @Test
  void importsAValidFontComputesMetadataSavesContentAndAuditsIt() {
    DesignSystemFont font =
        useCase.importFont(
            new DesignSystemFontUpload("manrope", "  Manrope  ", "latin", SAMPLE_CONTENT));

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(font)
        .isEqualTo(
            new DesignSystemFont(
                "manrope", "Manrope", "latin", SAMPLE_SHA256, SAMPLE_CONTENT.length));
    assertThat(font.version()).isEqualTo("78636849015e");
    assertThat(stored).containsExactly(font);
    assertThat(storedContent).isEqualTo(SAMPLE_CONTENT);
    assertThat(auditLog.events()).hasSize(1);
    AuditEvent event = auditLog.events().getFirst();
    assertThat(event.eventType()).isEqualTo(AuditEventType.DESIGN_SYSTEM_FONT_UPLOADED);
    assertThat(event.actor()).isEqualTo(SUBJECT);
    assertThat(event.personId()).isEqualTo(PERSON_ID);
    assertThat(event.details())
        .containsEntry("fontKey", "manrope")
        .containsEntry("label", "Manrope")
        .containsEntry("category", "latin")
        .containsEntry("byteSize", "4")
        .containsEntry("sha256", SAMPLE_SHA256);
  }

  @Test
  void checksAuthorizationBeforeAnyFormatValidation() {
    authorized = false;

    assertThatThrownBy(() -> useCase.importFont(new DesignSystemFontUpload(null, null, null, null)))
        .isInstanceOf(AccessDeniedException.class);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    assertThat(stored).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsInvalidFieldsWithStableCodesWithoutSavingOrAuditing() {
    assertThatThrownBy(() -> useCase.importFont(new DesignSystemFontUpload(null, null, null, null)))
        .isInstanceOfSatisfying(
            DesignSystemFontValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.KEY, DesignSystemFontFieldError.REQUIRED),
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.LABEL, DesignSystemFontFieldError.REQUIRED),
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.CATEGORY,
                            DesignSystemFontFieldError.REQUIRED),
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.FILE, DesignSystemFontFieldError.REQUIRED)));

    assertThatThrownBy(() ->
            useCase.importFont(
                new DesignSystemFontUpload("Manrope", "a".repeat(101), "cyrillic", new byte[0])))
        .isInstanceOfSatisfying(
            DesignSystemFontValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.KEY,
                            DesignSystemFontFieldError.INVALID_FONT_KEY),
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.LABEL, DesignSystemFontFieldError.TOO_LONG),
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.CATEGORY,
                            DesignSystemFontFieldError.INVALID_CATEGORY),
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.FILE,
                            DesignSystemFontFieldError.INVALID_FONT_FILE)));

    byte[] tooLarge = new byte[DesignSystemFont.MAX_FILE_BYTES + 1];
    System.arraycopy(SAMPLE_CONTENT, 0, tooLarge, 0, SAMPLE_CONTENT.length);
    assertThatThrownBy(() ->
            useCase.importFont(new DesignSystemFontUpload("manrope", "Manrope", "latin", tooLarge)))
        .isInstanceOfSatisfying(
            DesignSystemFontValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.FILE,
                            DesignSystemFontFieldError.FILE_TOO_LARGE)));

    assertThatThrownBy(() ->
            useCase.importFont(
                new DesignSystemFontUpload(
                    "a".repeat(101),
                    "Manrope",
                    "latin",
                    "NOTW".getBytes(StandardCharsets.ISO_8859_1))))
        .isInstanceOfSatisfying(
            DesignSystemFontValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.KEY, DesignSystemFontFieldError.TOO_LONG),
                        new DesignSystemFontFieldError(
                            DesignSystemFontFieldError.FILE,
                            DesignSystemFontFieldError.INVALID_FONT_FILE)));

    assertThat(stored).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsImportedAndBuiltInKeyOrLabelCollisions() {
    for (String key : List.of("manrope", "geist")) {
      keyExists = key.equals("manrope");
      assertThatThrownBy(() ->
              useCase.importFont(
                  new DesignSystemFontUpload(key, "Libellé", "latin", SAMPLE_CONTENT)))
          .isInstanceOf(FontKeyAlreadyExistsException.class);
    }
    keyExists = false;

    for (String label : List.of("Manrope", "Geist", "INTER")) {
      labelExists = label.equals("Manrope");
      assertThatThrownBy(() ->
              useCase.importFont(
                  new DesignSystemFontUpload("autre", label, "latin", SAMPLE_CONTENT)))
          .isInstanceOf(FontLabelAlreadyExistsException.class);
    }

    assertThat(stored).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }
}
