package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecordAuditEntryUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000200");
  private static final Instant NOW = Instant.parse("2026-12-21T10:15:30.123456789Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private final FakeAuditLogRepository repository = new FakeAuditLogRepository();
  private final List<UUID> pseudonymized = new ArrayList<>();
  private final PersonPseudonymizer pseudonymizer =
      personId -> {
        pseudonymized.add(personId);
        return "psn-" + personId;
      };
  private final RecordAuditEntryUseCase useCase =
      new RecordAuditEntryUseCase(repository, pseudonymizer, () -> "trace-abc", CLOCK);

  @Test
  void recordsEntryWithPseudonymizedPersonCorrelationAndMicrosecondTimestamp() {
    AuditEntry entry =
        useCase.record(
            new AuditEvent(
                "system",
                AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
                PERSON_ID,
                Map.of("source", "bootstrap")));

    assertThat(entry.sequence()).isEqualTo(1L);
    assertThat(entry.occurredAt()).isEqualTo(Instant.parse("2026-12-21T10:15:30.123456Z"));
    assertThat(entry.actor()).isEqualTo("system");
    assertThat(entry.eventType()).isEqualTo(AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED);
    assertThat(entry.personPseudonym()).isEqualTo("psn-" + PERSON_ID);
    assertThat(entry.correlationId()).isEqualTo("trace-abc");
    assertThat(entry.details()).containsEntry("source", "bootstrap");
    assertThat(entry.previousHash()).isNull();
    assertThat(entry.hash()).isEqualTo(entry.recalculateHash());
    assertThat(pseudonymized).containsExactly(PERSON_ID);
    assertThat(repository.lockCount()).isEqualTo(1);
  }

  @Test
  void chainsConsecutiveEntriesAndLeavesPseudonymNullWithoutPerson() {
    AuditEntry first =
        useCase.record(
            new AuditEvent(
                "system", AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED, PERSON_ID, Map.of()));
    AuditEntry second =
        useCase.record(
            new AuditEvent("anonymous", AuditEventType.ACCESS_DENIED, null, Map.of("reason", "X")));

    assertThat(second.sequence()).isEqualTo(2L);
    assertThat(second.previousHash()).isEqualTo(first.hash());
    assertThat(second.personPseudonym()).isNull();
    assertThat(pseudonymized).containsExactly(PERSON_ID);
    assertThat(repository.lockCount()).isEqualTo(2);
  }

  @Test
  void rejectsNullEvent() {
    assertThatThrownBy(() -> useCase.record(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejectsBlankActorAndBlankValidationErrorCodes() {
    assertThatThrownBy(() -> new AuditEvent(" ", AuditEventType.ACCESS_DENIED, null, Map.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("acteur");
    assertThatThrownBy(() -> new AuditFieldError(" ", "CODE"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new AuditFieldError("field", " "))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
