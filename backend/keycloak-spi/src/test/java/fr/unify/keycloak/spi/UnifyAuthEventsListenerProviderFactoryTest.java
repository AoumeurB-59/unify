package fr.unify.keycloak.spi;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.keycloak.Config;
import org.keycloak.events.Event;
import org.keycloak.events.EventListenerProvider;
import org.keycloak.events.EventType;

class UnifyAuthEventsListenerProviderFactoryTest {

  private HttpServer server;

  @AfterEach
  void cleanUp() {
    System.clearProperty(UnifyAuthEventsListenerProviderFactory.ENDPOINT_ENVIRONMENT);
    System.clearProperty(UnifyAuthEventsListenerProviderFactory.SECRET_ENVIRONMENT);
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void returnsProviderIdAndCreatesInactiveProviderWhenUnconfigured() {
    UnifyAuthEventsListenerProviderFactory factory = new UnifyAuthEventsListenerProviderFactory();
    factory.init(null);
    factory.postInit(null);

    EventListenerProvider provider = factory.create(null);
    provider.onEvent(event(EventType.LOGIN));
    provider.onEvent(new org.keycloak.events.admin.AdminEvent(), false);
    provider.close();
    factory.close();

    assertThat(factory.getId()).isEqualTo("unify-auth-events");
    assertThat(provider).isNotNull();
  }

  @Test
  void staysInactiveWhenSecretIsMissingEvenIfEndpointIsSet() {
    System.setProperty(
        UnifyAuthEventsListenerProviderFactory.ENDPOINT_ENVIRONMENT,
        "http://127.0.0.1:1/api/v1/internal/auth-events");
    UnifyAuthEventsListenerProviderFactory factory = new UnifyAuthEventsListenerProviderFactory();

    factory.init(null);
    EventListenerProvider provider = factory.create(null);
    provider.onEvent(event(EventType.LOGIN));
    factory.close();

    assertThat(provider).isNotNull();
  }

  @Test
  void readsEndpointAndSecretFromConfigScopeFallback() throws Exception {
    CountDownLatch received = new CountDownLatch(1);
    AtomicReference<String> secret = new AtomicReference<>();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/api/v1/internal/auth-events",
        exchange -> {
          secret.set(exchange.getRequestHeaders().getFirst(HttpAuthEventSender.SECRET_HEADER));
          exchange.getRequestBody().readAllBytes();
          exchange.sendResponseHeaders(202, -1);
          exchange.close();
          received.countDown();
        });
    server.start();
    System.setProperty(UnifyAuthEventsListenerProviderFactory.ENDPOINT_ENVIRONMENT, " ");
    Config.SystemPropertiesScope scope = new Config.SystemPropertiesScope("unify.test.");
    System.setProperty(
        "unify.test." + UnifyAuthEventsListenerProviderFactory.ENDPOINT_ENVIRONMENT,
        "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1/internal/auth-events");
    System.setProperty(
        "unify.test." + UnifyAuthEventsListenerProviderFactory.SECRET_ENVIRONMENT, "scope-secret");
    UnifyAuthEventsListenerProviderFactory factory = new UnifyAuthEventsListenerProviderFactory();
    factory.init(scope);
    EventListenerProvider provider = factory.create(null);

    provider.onEvent(event(EventType.LOGIN));

    assertThat(received.await(5, TimeUnit.SECONDS)).isTrue();
    assertThat(secret.get()).isEqualTo("scope-secret");
    System.clearProperty(
        "unify.test." + UnifyAuthEventsListenerProviderFactory.ENDPOINT_ENVIRONMENT);
    System.clearProperty("unify.test." + UnifyAuthEventsListenerProviderFactory.SECRET_ENVIRONMENT);
    factory.close();
  }

  @Test
  void sendsEventToConfiguredEndpointWithConfiguredSecret() throws Exception {
    CountDownLatch received = new CountDownLatch(1);
    AtomicReference<String> body = new AtomicReference<>();
    AtomicReference<String> secret = new AtomicReference<>();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/api/v1/internal/auth-events",
        exchange -> {
          secret.set(exchange.getRequestHeaders().getFirst(HttpAuthEventSender.SECRET_HEADER));
          body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          exchange.sendResponseHeaders(202, -1);
          exchange.close();
          received.countDown();
        });
    server.start();
    System.setProperty(
        UnifyAuthEventsListenerProviderFactory.ENDPOINT_ENVIRONMENT,
        "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1/internal/auth-events");
    System.setProperty(UnifyAuthEventsListenerProviderFactory.SECRET_ENVIRONMENT, "s3cr3t");
    UnifyAuthEventsListenerProviderFactory factory = new UnifyAuthEventsListenerProviderFactory();
    factory.init(null);
    EventListenerProvider provider = factory.create(null);

    provider.onEvent(event(EventType.LOGIN));

    assertThat(received.await(5, TimeUnit.SECONDS)).isTrue();
    assertThat(secret.get()).isEqualTo("s3cr3t");
    assertThat(body.get())
        .contains("\"eventType\":\"LOGIN_SUCCEEDED\"")
        .contains("\"subject\":\"subject-1\"");
    factory.close();
  }

  private static Event event(EventType type) {
    Event event = new Event();
    event.setId("event-id");
    event.setType(type);
    event.setTime(Instant.parse("2026-12-22T10:15:30Z").toEpochMilli());
    event.setUserId("subject-1");
    return event;
  }
}
