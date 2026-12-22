package fr.unify.keycloak.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpAuthEventSenderTest {

  private HttpServer server;
  private final AtomicReference<String> receivedBody = new AtomicReference<>();
  private final AtomicReference<String> receivedSecret = new AtomicReference<>();
  private final AtomicReference<String> receivedPath = new AtomicReference<>();

  @BeforeEach
  void startServer() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/api/v1/internal/auth-events",
        exchange -> {
          receivedPath.set(exchange.getRequestURI().getPath());
          receivedSecret.set(exchange.getRequestHeaders().getFirst("X-Unify-Service-Secret"));
          receivedBody.set(
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          exchange.sendResponseHeaders(202, -1);
          exchange.close();
        });
    server.start();
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  private URI endpoint() {
    return URI.create(
        "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1/internal/auth-events");
  }

  @Test
  void postsEventJsonWithServiceSecretHeader() {
    HttpAuthEventSender sender = new HttpAuthEventSender(endpoint(), "s3cr3t");
    AuthEventPayload payload =
        new AuthEventPayload(
            "evt-1",
            "LOGIN_SUCCEEDED",
            "subject-1",
            Instant.parse("2026-12-22T10:15:30Z"),
            Map.of("clientId", "unify-web"));

    sender.send(payload);

    assertThat(receivedPath.get()).isEqualTo("/api/v1/internal/auth-events");
    assertThat(receivedSecret.get()).isEqualTo("s3cr3t");
    assertThat(receivedBody.get())
        .contains("\"eventType\":\"LOGIN_SUCCEEDED\"")
        .contains("\"subject\":\"subject-1\"")
        .contains("\"clientId\":\"unify-web\"");
  }

  @Test
  void rejectsMissingSecret() {
    assertThatThrownBy(() -> new HttpAuthEventSender(endpoint(), null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new HttpAuthEventSender(endpoint(), " "))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void toleratesErrorStatusCode() {
    server.removeContext("/api/v1/internal/auth-events");
    server.createContext(
        "/api/v1/internal/auth-events",
        exchange -> {
          exchange.sendResponseHeaders(500, -1);
          exchange.close();
        });

    new HttpAuthEventSender(endpoint(), "s3cr3t")
        .send(
            new AuthEventPayload("evt-1", "LOGIN_SUCCEEDED", "subject-1", Instant.now(), Map.of()));
  }

  @Test
  void doesNotFailWhenBackendIsUnavailable() {
    URI endpoint = URI.create("http://127.0.0.1:1/api/v1/internal/auth-events");
    HttpAuthEventSender sender = new HttpAuthEventSender(endpoint, "s3cr3t");

    sender.send(
        new AuthEventPayload("evt-1", "LOGIN_SUCCEEDED", "subject-1", Instant.now(), Map.of()));
  }
}
