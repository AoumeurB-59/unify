package fr.unify.keycloak.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.keycloak.events.Event;
import org.keycloak.events.EventType;

class UnifyAuthEventsListenerProviderTest {

  private static Event event(EventType type) {
    Event event = new Event();
    event.setId("event-id");
    event.setType(type);
    event.setTime(Instant.parse("2026-12-22T10:15:30Z").toEpochMilli());
    event.setUserId("subject-1");
    return event;
  }

  @Test
  void sendsMappedAuthenticationEventsThroughExecutor() {
    List<AuthEventPayload> sent = new ArrayList<>();
    UnifyAuthEventsListenerProvider provider =
        new UnifyAuthEventsListenerProvider(sent::add, Runnable::run);

    provider.onEvent(event(EventType.LOGIN));
    provider.onEvent(event(EventType.LOGOUT));

    assertThat(sent)
        .singleElement()
        .satisfies(payload -> {
          assertThat(payload.eventType()).isEqualTo("LOGIN_SUCCEEDED");
          assertThat(payload.subject()).isEqualTo("subject-1");
        });
  }

  @Test
  void swallowsSenderFailureAndContinues() {
    List<String> received = new ArrayList<>();
    int[] attempts = {0};
    UnifyAuthEventsListenerProvider provider =
        new UnifyAuthEventsListenerProvider(
            payload -> {
              attempts[0]++;
              if (attempts[0] == 1) {
                throw new IllegalStateException("backend indisponible");
              }
              received.add(payload.eventType());
            },
            Runnable::run);

    provider.onEvent(event(EventType.LOGIN));
    provider.onEvent(event(EventType.LOGIN_ERROR));

    assertThat(received).containsExactly("LOGIN_FAILED");
  }

  @Test
  void doesNothingWhenNotConfigured() {
    UnifyAuthEventsListenerProvider provider =
        new UnifyAuthEventsListenerProvider(null, Runnable::run);

    provider.onEvent(event(EventType.LOGIN));
    provider.onEvent(new org.keycloak.events.admin.AdminEvent(), true);
    provider.close();
  }
}
