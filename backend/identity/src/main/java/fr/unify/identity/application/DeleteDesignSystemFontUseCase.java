package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.BuiltInDesignSystemFonts;
import fr.unify.identity.domain.DesignSystemFont;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de suppression d'une police importée du design system, réservé aux détenteurs de la
 * permission {@code identity/design-system/UPDATE}. Une police livrée est refusée ({@link
 * FontBuiltInException}) et une police référencée par au moins un thème, y compris un thème
 * invalide stocké, est refusée ({@link FontInUseException}). La suppression et sa trace d'audit
 * {@code DESIGN_SYSTEM_FONT_DELETED} sont écrites dans la même transaction.
 */
public class DeleteDesignSystemFontUseCase {

  private final DesignSystemFontRepository fonts;
  private final DesignSystemThemeRepository themes;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final AuditLogRecorder auditLog;

  public DeleteDesignSystemFontUseCase(
      DesignSystemFontRepository fonts,
      DesignSystemThemeRepository themes,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditLogRecorder auditLog) {
    this.fonts = Objects.requireNonNull(fonts, "fonts");
    this.themes = Objects.requireNonNull(themes, "themes");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public void deleteFont(String key) {
    Objects.requireNonNull(key, "key");
    authorization.require(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    if (BuiltInDesignSystemFonts.containsKey(key)) {
      throw new FontBuiltInException(key);
    }
    DesignSystemFont font = fonts.findByKey(key).orElseThrow(() -> new FontNotFoundException(key));
    if (themes.referencesFontKey(font.key())) {
      throw new FontInUseException(font.key());
    }
    if (!fonts.deleteByKey(font.key())) {
      throw new FontNotFoundException(key);
    }
    auditLog.record(
        DesignSystemAudit.event(
            currentSubject,
            accounts,
            AuditEventType.DESIGN_SYSTEM_FONT_DELETED,
            Map.of(
                "fontKey", font.key(),
                "label", font.label(),
                "category", font.category())));
  }
}
