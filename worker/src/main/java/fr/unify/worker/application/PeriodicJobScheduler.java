package fr.unify.worker.application;

import fr.unify.shared.application.DomainEvent;
import fr.unify.shared.application.DomainEventPublisher;
import fr.unify.shared.application.PeriodicJobType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Planifie les traitements périodiques du lot 1 en publiant les événements de domaine
 * correspondants via l'outbox. La clé d'idempotence est le début du créneau courant : plusieurs
 * instances ou plusieurs ticks dans le même créneau ne créent qu'un seul job par type (ADR 0036).
 */
public final class PeriodicJobScheduler {

  private final DomainEventPublisher publisher;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;
  private final Duration interval;

  public PeriodicJobScheduler(
      DomainEventPublisher publisher,
      TransactionTemplate transactionTemplate,
      Clock clock,
      Duration interval) {
    this.publisher = Objects.requireNonNull(publisher, "publisher");
    this.transactionTemplate = Objects.requireNonNull(transactionTemplate, "transactionTemplate");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.interval = Objects.requireNonNull(interval, "interval");
    if (interval.toSeconds() <= 0) {
      throw new IllegalArgumentException("L'intervalle périodique doit être strictement positif");
    }
  }

  /** Met en file, de façon idempotente, les traitements périodiques dus pour le créneau courant. */
  public void enqueueDuePeriodicJobs() {
    String slotKey = slotStart(clock.instant(), interval).toString();
    for (PeriodicJobType type : PeriodicJobType.values()) {
      publish(type, slotKey);
    }
  }

  static Instant slotStart(Instant now, Duration interval) {
    long seconds = interval.toSeconds();
    return Instant.ofEpochSecond(Math.floorDiv(now.getEpochSecond(), seconds) * seconds);
  }

  private void publish(PeriodicJobType type, String slotKey) {
    transactionTemplate.executeWithoutResult(
        status -> publisher.publish(DomainEvent.of(type.name(), slotKey)));
  }
}
