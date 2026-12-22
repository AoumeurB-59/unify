package fr.unify.worker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import fr.unify.shared.application.DomainEventPublisher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

class PeriodicJobSchedulerTest {

  @Test
  void alignsIdempotencySlotOnConfiguredInterval() {
    assertThat(
            PeriodicJobScheduler.slotStart(
                Instant.parse("2026-06-15T13:45:30Z"), Duration.ofHours(1)))
        .isEqualTo(Instant.parse("2026-06-15T13:00:00Z"));
    assertThat(
            PeriodicJobScheduler.slotStart(
                Instant.parse("2026-06-15T13:45:30Z"), Duration.ofDays(1)))
        .isEqualTo(Instant.parse("2026-06-15T00:00:00Z"));
  }

  @Test
  void rejectsNonPositiveInterval() {
    DomainEventPublisher publisher = mock(DomainEventPublisher.class);
    TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    Clock clock = Clock.fixed(Instant.parse("2026-06-15T12:00:00Z"), java.time.ZoneOffset.UTC);

    assertThatThrownBy(
            () -> new PeriodicJobScheduler(publisher, transactionTemplate, clock, Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            new PeriodicJobScheduler(publisher, transactionTemplate, clock, Duration.ofSeconds(-5)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
