package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CancelAdministrativeEmailChangeUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000811");
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");
  private static final String ADMIN_SUBJECT = "subject-admin";

  private final FakeEmailChangeRequestRepository requests = new FakeEmailChangeRequestRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final CancelAdministrativeEmailChangeUseCase useCase =
      new CancelAdministrativeEmailChangeUseCase(
          requests, auditLog, Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void cancelsExistingRequestAndAuditsWithAdministratorActorAndChannel() {
    requests.add(
        EmailChangeRequest.create(
            PERSON_ID,
            "nouvelle@example.test",
            null,
            "subject-marie",
            EmailChangeChannel.ADMINISTRATION,
            NOW.minusSeconds(60)));

    useCase.cancel(PERSON_ID, ADMIN_SUBJECT);

    assertThat(requests.findByPersonId(PERSON_ID)).isEmpty();
    assertThat(requests.deleteExpiredCalls()).isEqualTo(1);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERSON_EMAIL_CHANGE_CANCELLED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).isEqualTo(Map.of("channel", "ADMINISTRATION"));
        });
  }

  @Test
  void isIdempotentWithoutAuditWhenNoRequestExists() {
    useCase.cancel(PERSON_ID, ADMIN_SUBJECT);

    assertThat(requests.size()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }
}
