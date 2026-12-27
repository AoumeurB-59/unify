package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.UserAccount;
import java.util.Map;
import java.util.Objects;

/** Fabrique les événements d'audit des mutations du catalogue des thèmes du design system. */
final class DesignSystemThemeAudit {

  private DesignSystemThemeAudit() {}

  static AuditEvent event(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditEventType eventType,
      Map<String, String> details) {
    Objects.requireNonNull(currentSubject, "currentSubject");
    Objects.requireNonNull(accounts, "accounts");
    Objects.requireNonNull(eventType, "eventType");
    Objects.requireNonNull(details, "details");
    String subject = AccountAudit.requireAuthenticatedActor(currentSubject);
    UserAccount account =
        accounts
            .findBySubject(subject)
            .orElseThrow(() ->
                new IllegalStateException(
                    "Compte utilisateur introuvable pour le sujet " + subject));
    return new AuditEvent(subject, eventType, account.personId(), details);
  }
}
