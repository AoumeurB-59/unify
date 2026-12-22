package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditActors;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.UserAccount;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecordAuthenticationEventUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000120");
  private static final Instant OCCURRED_AT = Instant.parse("2026-12-22T09:30:00Z");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final RecordAuthenticationEventUseCase useCase =
      new RecordAuthenticationEventUseCase(accounts, auditLog);

  @Test
  void recordsAuthenticationEventForKnownAccountWithPseudonymizablePerson() {
    accounts.add(UserAccount.create(PERSON_ID, "subject-alice", Set.of()));

    useCase.record(
        new AuthenticationEvent(
            "event-123",
            AuditEventType.LOGIN_SUCCEEDED,
            "subject-alice",
            OCCURRED_AT,
            Map.of(
                "clientId", "unify-web",
                "ipAddress", "192.0.2.10",
                "eventId", "detail-qui-ne-doit-pas-ecraser")));

    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(AuditActors.KEYCLOAK);
          assertThat(event.eventType()).isEqualTo(AuditEventType.LOGIN_SUCCEEDED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.occurredAt()).isEqualTo(OCCURRED_AT);
          assertThat(event.details())
              .containsEntry("eventId", "event-123")
              .containsEntry("clientId", "unify-web")
              .containsEntry("ipAddress", "192.0.2.10");
        });
  }

  @Test
  void recordsFailedLoginWithoutKnownSubjectWithoutPerson() {
    useCase.record(
        new AuthenticationEvent(
            "event-456",
            AuditEventType.LOGIN_FAILED,
            null,
            OCCURRED_AT,
            Map.of("error", "INVALID_USER_CREDENTIALS")));

    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(AuditActors.KEYCLOAK);
          assertThat(event.eventType()).isEqualTo(AuditEventType.LOGIN_FAILED);
          assertThat(event.personId()).isNull();
          assertThat(event.details()).containsEntry("error", "INVALID_USER_CREDENTIALS");
        });
  }

  @Test
  void ignoresNullDetailValuesAndUnknownSubject() {
    Map<String, String> details = new HashMap<>();
    details.put("clientId", "unify-web");
    details.put("error", null);
    details.put("empty", " ");

    useCase.record(
        new AuthenticationEvent(
            null, AuditEventType.MFA_ENABLED, "subject-inconnu", null, details));

    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.personId()).isNull();
          assertThat(event.occurredAt()).isNull();
          assertThat(event.details()).containsExactly(Map.entry("clientId", "unify-web"));
        });
  }

  @Test
  void rejectsNonAuthenticationEventTypes() {
    assertThatThrownBy(() ->
            useCase.record(
                new AuthenticationEvent(
                    "event-789",
                    AuditEventType.ACCESS_DENIED,
                    "subject-alice",
                    OCCURRED_AT,
                    Map.of())))
        .isInstanceOf(AuditValidationException.class)
        .satisfies(exception ->
            assertThat(((AuditValidationException) exception).errors())
                .containsExactly(new AuditFieldError("eventType", "INVALID_EVENT_TYPE")));
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsBlankSubject() {
    assertThatThrownBy(() ->
            useCase.record(
                new AuthenticationEvent(
                    "event-790", AuditEventType.LOGIN_FAILED, "  ", OCCURRED_AT, Map.of())))
        .isInstanceOf(AuditValidationException.class);
    assertThat(auditLog.events()).isEmpty();
  }
}
