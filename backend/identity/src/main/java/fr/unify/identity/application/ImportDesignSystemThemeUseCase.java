package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.DesignSystemTheme;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'import d'un thème du design system (ADR 0041), réservé aux détenteurs de la
 * permission {@code identity/design-system/UPDATE}. L'autorisation est vérifiée avant tout contrôle
 * de format. Le backend ne valide que l'enveloppe (libellé, objet JSON, version de schéma, taille,
 * unicité du libellé) ; la validation complète du document relève du client. L'import et sa trace
 * d'audit {@code DESIGN_SYSTEM_THEME_IMPORTED} sont écrits dans la même transaction.
 */
public class ImportDesignSystemThemeUseCase {

  private final DesignSystemThemeRepository themes;
  private final DesignSystemThemeImportParser parser;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final AuditLogRecorder auditLog;

  public ImportDesignSystemThemeUseCase(
      DesignSystemThemeRepository themes,
      DesignSystemThemeImportParser parser,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditLogRecorder auditLog) {
    this.themes = Objects.requireNonNull(themes, "themes");
    this.parser = Objects.requireNonNull(parser, "parser");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public DesignSystemTheme importTheme(String rawBody) {
    authorization.require(IdentityPermissions.DESIGN_SYSTEM_UPDATE);
    DesignSystemThemeImportPayload payload = parser.parse(rawBody);
    List<DesignSystemThemeFieldError> errors = new ArrayList<>();
    String label = payload.label() == null ? "" : payload.label().strip();
    if (label.isEmpty()) {
      errors.add(
          new DesignSystemThemeFieldError(
              DesignSystemThemeFieldError.LABEL, DesignSystemThemeFieldError.REQUIRED));
    } else if (label.length() > DesignSystemTheme.LABEL_MAX_LENGTH) {
      errors.add(
          new DesignSystemThemeFieldError(
              DesignSystemThemeFieldError.LABEL, DesignSystemThemeFieldError.TOO_LONG));
    }
    errors.addAll(payload.configErrors());
    if (!errors.isEmpty()) {
      throw new DesignSystemThemeValidationException(errors);
    }
    String config = payload.config();
    if (config == null) {
      throw new DesignSystemThemeValidationException(
          List.of(
              new DesignSystemThemeFieldError(
                  DesignSystemThemeFieldError.CONFIG,
                  DesignSystemThemeFieldError.INVALID_THEME_CONFIG)));
    }
    if (config.length() > DesignSystemThemeImportParser.CONFIG_MAX_LENGTH) {
      throw new DesignSystemThemeValidationException(
          List.of(
              new DesignSystemThemeFieldError(
                  DesignSystemThemeFieldError.CONFIG, DesignSystemThemeFieldError.TOO_LONG)));
    }
    if (themes.existsByLabelIgnoreCase(label)) {
      throw new ThemeLabelAlreadyExistsException(label);
    }
    String subject = AccountAudit.requireAuthenticatedActor(currentSubject);
    UserAccount account =
        accounts
            .findBySubject(subject)
            .orElseThrow(() ->
                new IllegalStateException(
                    "Compte utilisateur introuvable pour le sujet " + subject));
    String key = UUID.randomUUID().toString();
    DesignSystemTheme theme = new DesignSystemTheme(key, label, false, false, config);
    themes.save(theme);
    auditLog.record(
        new AuditEvent(
            subject,
            AuditEventType.DESIGN_SYSTEM_THEME_IMPORTED,
            account.personId(),
            Map.of("themeKey", key, "label", label)));
    return theme;
  }
}
