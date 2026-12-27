package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.DesignSystemTheme;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de suppression d'un thème importé du catalogue (ADR 0041), réservé aux détenteurs de
 * la permission {@code identity/design-system/UPDATE}. Les thèmes livrés et le thème par défaut ne
 * peuvent pas être supprimés. La suppression et sa trace d'audit {@code
 * DESIGN_SYSTEM_THEME_DELETED} sont écrites dans la même transaction.
 */
public class DeleteDesignSystemThemeUseCase {

  private final DesignSystemThemeRepository themes;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final AuditLogRecorder auditLog;

  public DeleteDesignSystemThemeUseCase(
      DesignSystemThemeRepository themes,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditLogRecorder auditLog) {
    this.themes = Objects.requireNonNull(themes, "themes");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public void deleteTheme(String key) {
    Objects.requireNonNull(key, "key");
    authorization.require(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    DesignSystemTheme theme =
        themes.findByKey(key).orElseThrow(() -> new DesignSystemThemeNotFoundException(key));
    if (theme.builtIn()) {
      throw new ThemeBuiltInException(theme.key());
    }
    if (theme.isDefault()) {
      throw new ThemeDefaultException(theme.key());
    }
    if (!themes.deleteByKey(theme.key())) {
      throw new DesignSystemThemeNotFoundException(key);
    }
    auditLog.record(
        DesignSystemThemeAudit.event(
            currentSubject,
            accounts,
            AuditEventType.DESIGN_SYSTEM_THEME_DELETED,
            Map.of("themeKey", theme.key(), "label", theme.label())));
  }
}
