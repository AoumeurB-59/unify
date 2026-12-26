package fr.unify.identity.application;

import fr.unify.shared.application.DomainEvent;
import fr.unify.shared.application.DomainEventPublisher;
import java.util.ArrayList;
import java.util.List;

final class FakeDomainEventPublisher implements DomainEventPublisher {

  private final List<DomainEvent> events = new ArrayList<>();

  List<DomainEvent> events() {
    return List.copyOf(events);
  }

  @Override
  public void publish(DomainEvent event) {
    events.add(event);
  }
}
