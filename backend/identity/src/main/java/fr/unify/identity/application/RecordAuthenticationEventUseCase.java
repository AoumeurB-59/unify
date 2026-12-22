package fr.unify.identity.application;

import fr.unify.identity.domain.AuditActors;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.UserAccount;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Enregistre un événement d'authentification Keycloak dans le journal d'audit (ADR 0030, ADR 0034)
 * : résout le Compte utilisateur du sujet {@code sub} pour rattacher la Personne (qui sera
 * pseudonymisée par le journal) et conserve l'heure et les détails techniques fournis.
 */
public final class RecordAuthenticationEventUseCase {

  private final UserAccountRepository accounts;
  private final AuditLogRecorder auditLog;

  public RecordAuthenticationEventUseCase(
      UserAccountRepository accounts, AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  public AuditEntry record(AuthenticationEvent event) {
    Objects.requireNonNull(event, "event");
    List<AuditFieldError> errors = new ArrayList<>();
    if (!isAuthenticationType(event.eventType())) {
      errors.add(new AuditFieldError("eventType", "INVALID_EVENT_TYPE"));
    }
    if (hasBlankSubject(event.subject())) {
      errors.add(new AuditFieldError("subject", "INVALID_SUBJECT"));
    }
    if (!errors.isEmpty()) {
      throw new AuditValidationException(errors);
    }
    UUID personId =
        Optional.ofNullable(event.subject())
            .flatMap(accounts::findBySubject)
            .map(UserAccount::personId)
            .orElse(null);
    return auditLog.record(
        new AuditEvent(
            AuditActors.KEYCLOAK,
            event.eventType(),
            personId,
            sanitizedDetails(event),
            event.occurredAt()));
  }

  private static boolean isAuthenticationType(AuditEventType type) {
    return Optional.ofNullable(type).filter(AuditEventType::isAuthenticationEvent).isPresent();
  }

  private static boolean hasBlankSubject(String subject) {
    return Optional.ofNullable(subject).filter(String::isBlank).isPresent();
  }

  private static Map<String, String> sanitizedDetails(AuthenticationEvent event) {
    Stream<Map.Entry<String, String>> eventId =
        Optional.ofNullable(event.eventId())
            .filter(value -> !value.isBlank())
            .map(value -> Map.entry("eventId", value))
            .stream();
    Stream<Map.Entry<String, String>> supplied =
        Optional.ofNullable(event.details()).orElse(Map.of()).entrySet().stream()
            .filter(entry -> isPopulated(entry.getKey()))
            .filter(entry -> isPopulated(entry.getValue()));
    return Stream.concat(eventId, supplied)
        .collect(
            Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, TreeMap::new));
  }

  private static boolean isPopulated(String value) {
    return Optional.ofNullable(value).filter(text -> !text.isBlank()).isPresent();
  }
}
