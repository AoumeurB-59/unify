package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class FakeAuditLogRecorder implements AuditLogRecorder {

  private final List<AuditEvent> events = new ArrayList<>();

  List<AuditEvent> events() {
    return List.copyOf(events);
  }

  @Override
  public AuditEntry record(AuditEvent event) {
    return capture(event);
  }

  @Override
  public AuditEntry recordAccessDenied(AuditEvent event) {
    return capture(event);
  }

  private AuditEntry capture(AuditEvent event) {
    events.add(event);
    return AuditEntry.create(
        UUID.randomUUID(),
        Instant.EPOCH,
        event.actor(),
        event.eventType(),
        null,
        "fake-correlation",
        event.details(),
        null);
  }
}
