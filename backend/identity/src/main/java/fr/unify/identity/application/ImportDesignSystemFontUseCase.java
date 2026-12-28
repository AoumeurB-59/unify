package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.BuiltInDesignSystemFonts;
import fr.unify.identity.domain.DesignSystemFont;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'import d'une police du design system, réservé aux détenteurs de la permission
 * {@code identity/design-system/UPDATE}. L'autorisation est vérifiée avant tout contrôle de format.
 * Le serveur calcule l'empreinte SHA-256 et la taille réelles, vérifie la signature binaire {@code
 * wOF2} et enregistre l'import avec sa trace d'audit {@code DESIGN_SYSTEM_FONT_UPLOADED} dans la
 * même transaction.
 */
public class ImportDesignSystemFontUseCase {

  private static final byte[] WOFF2_SIGNATURE = {'w', 'O', 'F', '2'};

  private final DesignSystemFontRepository fonts;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final AuditLogRecorder auditLog;

  public ImportDesignSystemFontUseCase(
      DesignSystemFontRepository fonts,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditLogRecorder auditLog) {
    this.fonts = Objects.requireNonNull(fonts, "fonts");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  /**
   * Vérifie la permission d'import sans inspecter le corps de la requête. Permet au contrôleur
   * d'opposer un refus d'accès avant toute analyse du multipart.
   */
  public void requireImportPermission() {
    authorization.require(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
  }

  @Transactional
  public DesignSystemFont importFont(DesignSystemFontUpload upload) {
    Objects.requireNonNull(upload, "upload");
    authorization.require(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    List<DesignSystemFontFieldError> errors = validate(upload);
    if (!errors.isEmpty()) {
      throw new DesignSystemFontValidationException(errors);
    }
    String key = upload.key();
    String label = upload.label().strip();
    if (BuiltInDesignSystemFonts.containsKey(key) || fonts.existsByKey(key)) {
      throw new FontKeyAlreadyExistsException(key);
    }
    if (BuiltInDesignSystemFonts.containsLabelIgnoreCase(label)
        || fonts.existsByLabelIgnoreCase(label)) {
      throw new FontLabelAlreadyExistsException(label);
    }
    byte[] content = upload.content();
    String sha256 = sha256Hex(content);
    DesignSystemFont font =
        new DesignSystemFont(key, label, upload.category(), sha256, content.length);
    fonts.save(font, content);
    auditLog.record(
        DesignSystemAudit.event(
            currentSubject,
            accounts,
            AuditEventType.DESIGN_SYSTEM_FONT_UPLOADED,
            Map.of(
                "fontKey", font.key(),
                "label", font.label(),
                "category", font.category(),
                "byteSize", String.valueOf(font.byteSize()),
                "sha256", font.sha256())));
    return font;
  }

  private static List<DesignSystemFontFieldError> validate(DesignSystemFontUpload upload) {
    List<DesignSystemFontFieldError> errors = new ArrayList<>();
    validateKey(upload.key(), errors);
    validateLabel(upload.label(), errors);
    validateCategory(upload.category(), errors);
    validateFile(upload.content(), errors);
    return errors;
  }

  private static void validateKey(String key, List<DesignSystemFontFieldError> errors) {
    if (key == null || key.isBlank()) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.KEY, DesignSystemFontFieldError.REQUIRED));
    } else if (key.length() > DesignSystemFont.KEY_MAX_LENGTH) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.KEY, DesignSystemFontFieldError.TOO_LONG));
    } else if (!key.matches("^[a-z0-9][a-z0-9-]*$")) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.KEY, DesignSystemFontFieldError.INVALID_FONT_KEY));
    }
  }

  private static void validateLabel(String label, List<DesignSystemFontFieldError> errors) {
    String trimmed = label == null ? "" : label.strip();
    if (trimmed.isEmpty()) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.LABEL, DesignSystemFontFieldError.REQUIRED));
    } else if (trimmed.length() > DesignSystemFont.LABEL_MAX_LENGTH) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.LABEL, DesignSystemFontFieldError.TOO_LONG));
    }
  }

  private static void validateCategory(String category, List<DesignSystemFontFieldError> errors) {
    if (category == null || category.isBlank()) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.CATEGORY, DesignSystemFontFieldError.REQUIRED));
    } else if (!DesignSystemFont.CATEGORIES.contains(category)) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.CATEGORY, DesignSystemFontFieldError.INVALID_CATEGORY));
    }
  }

  private static void validateFile(byte[] content, List<DesignSystemFontFieldError> errors) {
    if (content == null) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.FILE, DesignSystemFontFieldError.REQUIRED));
    } else if (content.length > DesignSystemFont.MAX_FILE_BYTES) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.FILE, DesignSystemFontFieldError.FILE_TOO_LARGE));
    } else if (content.length == 0 || !hasWoff2Signature(content)) {
      errors.add(
          new DesignSystemFontFieldError(
              DesignSystemFontFieldError.FILE, DesignSystemFontFieldError.INVALID_FONT_FILE));
    }
  }

  private static boolean hasWoff2Signature(byte[] content) {
    if (content.length < WOFF2_SIGNATURE.length) {
      return false;
    }
    for (int index = 0; index < WOFF2_SIGNATURE.length; index++) {
      if (content[index] != WOFF2_SIGNATURE[index]) {
        return false;
      }
    }
    return true;
  }

  private static String sha256Hex(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("Algorithme SHA-256 indisponible", exception);
    }
  }
}
