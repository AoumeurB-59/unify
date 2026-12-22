package fr.unify.worker;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "unify.worker.scheduling.enabled=false")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkerApplicationTest {

  static final OtlpCaptureServer OTLP = new OtlpCaptureServer();
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  static {
    POSTGRES.start();
    try {
      TestDatabase.createAppRole(POSTGRES);
    } catch (SQLException exception) {
      throw new IllegalStateException("Création du rôle applicatif impossible", exception);
    }
    TestDatabase.migrate(POSTGRES);
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", () -> TestDatabase.APP_USER);
    registry.add("spring.datasource.password", () -> TestDatabase.APP_PASSWORD);
  }

  @AfterAll
  static void tearDown() {
    POSTGRES.stop();
    OTLP.close();
  }

  @LocalServerPort private int port;

  private RestTestClient restTestClient;

  @BeforeEach
  void setUp() {
    restTestClient = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
  }

  @Test
  void exposesHealthEndpoint() {
    EntityExchangeResult<String> response =
        restTestClient
            .get()
            .uri("/actuator/health")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(response.getResponseBody()).contains("\"status\":\"UP\"");
  }

  @Test
  void exportsTracesMetricsAndLogsToOtlp() {
    restTestClient.get().uri("/actuator/health").exchange().expectStatus().isOk();

    await(
        "trace /actuator/health exportée",
        () ->
            OTLP.spans().stream()
                .anyMatch(span ->
                    span.serviceName().equals("unify-worker")
                        && span.span().getName().contains("/actuator/health")));
    await(
        "log worker exporté",
        () ->
            OTLP.logs().stream()
                .anyMatch(log ->
                    log.serviceName().equals("unify-worker")
                        && !log.logRecord().getBody().getStringValue().isBlank()));
    await(
        "métriques worker exportées",
        () ->
            OTLP.metrics().stream()
                .anyMatch(metric ->
                    metric.serviceName().equals("unify-worker") && !metric.name().isBlank()));
  }

  private static void await(String description, BooleanSupplier condition) {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() > deadline) {
        throw new AssertionError("Condition non satisfaite dans le délai : " + description);
      }
      try {
        Thread.sleep(100);
      } catch (InterruptedException exception) {
        Thread.currentThread().interrupt();
        throw new AssertionError("Attente interrompue : " + description, exception);
      }
    }
  }
}
