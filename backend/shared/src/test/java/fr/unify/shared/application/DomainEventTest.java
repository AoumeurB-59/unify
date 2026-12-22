package fr.unify.shared.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DomainEventTest {

  @Test
  void createsImmutableDomainEventWithCopyOfPayload() {
    Map<String, String> payload = new HashMap<>();
    payload.put("origin", "test");

    DomainEvent event =
        new DomainEvent(PeriodicJobType.PURGE_RETENTION.name(), "2026-06-15T12:00:00Z", payload);
    payload.put("origin", "mutated");

    assertThat(event.type()).isEqualTo("PURGE_RETENTION");
    assertThat(event.idempotencyKey()).isEqualTo("2026-06-15T12:00:00Z");
    assertThat(event.payload()).containsExactlyEntriesOf(Map.of("origin", "test"));
    assertThatThrownBy(() -> event.payload().put("other", "value"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void defaultsMissingPayloadToEmptyMap() {
    DomainEvent event = DomainEvent.of(PeriodicJobType.VERIFY_AUDIT_CHAIN.name(), "key");

    assertThat(event.payload()).isEmpty();
    assertThat(DomainEvent.of("TYPE", "key").payload()).isEmpty();
    assertThat(new DomainEvent("TYPE", "key", null).payload()).isEmpty();
  }

  @Test
  void rejectsBlankTypeOrIdempotencyKey() {
    assertThatThrownBy(() -> new DomainEvent(null, "key", Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DomainEvent(" ", "key", Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DomainEvent("TYPE", null, Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DomainEvent("TYPE", "  ", Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
