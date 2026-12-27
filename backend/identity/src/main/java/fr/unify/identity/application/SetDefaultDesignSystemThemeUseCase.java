package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.DesignSystemTheme;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de désignation du thème par défaut du catalogue (ADR 0041), réservé aux détenteurs de
 * la permission {@code identity/design-system/UPDATE}. Si le thème est déjà par défaut, l'opération
 * est idempotente : aucune écriture ni trace d'audit. Un changement effectif retire l'indicateur de
 * l'ancien thème puis désigne le nouveau, et écrit l'audit {@code
 * DESIGN_SYSTEM_DEFAULT_THEME_CHANGED} dans la même transaction.
 */
public class SetDefaultDesignSystemThemeUseCase {

  private final DesignSystemThemeRepository themes;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final AuditLogRecorder auditLog;

  public SetDefaultDesignSystemThemeUseCase(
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
  public void setDefaultTheme(String key) {
    Objects.requireNonNull(key, "key");
    authorization.require(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    DesignSystemTheme target =
        themes.findByKey(key).orElseThrow(() -> new DesignSystemThemeNotFoundException(key));
    if (target.isDefault()) {
      return;
    }
    String previousDefaultKey = themes.findDefault().map(DesignSystemTheme::key).orElse("");
    themes.setDefault(target.key());
    Map<String, String> details =
        Map.of("fromThemeKey", previousDefaultKey, "toThemeKey", target.key());
    auditLog.record(
        DesignSystemThemeAudit.event(
            currentSubject, accounts, AuditEventType.DESIGN_SYSTEM_DEFAULT_THEME_CHANGED, details));
  }
}
