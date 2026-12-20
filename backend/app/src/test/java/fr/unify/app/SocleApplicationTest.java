package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.app.OtlpCaptureServer.CapturedLog;
import fr.unify.app.OtlpCaptureServer.CapturedSpan;
import io.opentelemetry.proto.logs.v1.LogRecord;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SocleApplicationTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  @DynamicPropertySource
  static void otlpProperties(DynamicPropertyRegistry registry) {
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
  }

  @AfterAll
  static void closeOtlpCaptureServer() {
    OTLP.close();
  }

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;

  private RestTestClient restTestClient;

  @BeforeEach
  void setUp() {
    restTestClient = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
  }

  @Test
  void startsOnEmptyDatabaseAndExposesHealthEndpoint() {
    EntityExchangeResult<String> response =
        restTestClient
            .get()
            .uri("/api/v1/health")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(response.getResponseBody()).contains("\"status\":\"UP\"");
  }

  @Test
  void exposesActuatorReadinessProbe() {
    EntityExchangeResult<String> response =
        restTestClient
            .get()
            .uri("/actuator/health/readiness")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(response.getResponseBody()).contains("\"status\":\"UP\"");
  }

  @Test
  void appliesVersionedFlywayMigrations() {
    Integer appliedMigrations =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where success = true", Integer.class);

    assertThat(appliedMigrations).isGreaterThanOrEqualTo(1);
  }

  @Test
  void exposesVersionedOpenApiSpecification() {
    EntityExchangeResult<String> response =
        restTestClient
            .get()
            .uri("/v3/api-docs")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(response.getResponseBody())
        .contains("\"openapi\":\"3.1.0\"")
        .contains("\"title\":\"API Unify\"")
        .contains("\"operationId\":\"getHealth\"")
        .contains("/api/v1/health");
  }

  @Test
  void exportsTracesMetricsAndLogsToOtlpWithTraceCorrelation() {
    restTestClient.get().uri("/api/v1/health").exchange().expectStatus().isOk();

    await(
        "trace HTTP /api/v1/health exportée",
        () ->
            OTLP.spans().stream()
                .anyMatch(span ->
                    span.serviceName().equals("unify-backend")
                        && span.span().getName().contains("/api/v1/health")));
    await(
        "log du contrôleur exporté",
        () ->
            OTLP.logs().stream()
                .anyMatch(log ->
                    log.serviceName().equals("unify-backend")
                        && log.logRecord().getBody().getStringValue().contains("Health check")));
    await(
        "métriques exportées",
        () ->
            OTLP.metrics().stream()
                .anyMatch(metric ->
                    metric.serviceName().equals("unify-backend") && !metric.name().isBlank()));

    CapturedSpan healthSpan =
        OTLP.spans().stream()
            .filter(span -> span.serviceName().equals("unify-backend"))
            .filter(span -> span.span().getName().contains("/api/v1/health"))
            .findFirst()
            .orElseThrow();
    String traceId = OtlpCaptureServer.traceId(healthSpan.span());

    LogRecord correlatedLog =
        OTLP.logs().stream()
            .filter(log -> log.serviceName().equals("unify-backend"))
            .map(CapturedLog::logRecord)
            .filter(log -> log.getBody().getStringValue().contains("Health check requested"))
            .filter(log -> OtlpCaptureServer.traceId(log).equals(traceId))
            .findFirst()
            .orElseThrow(() -> new AssertionError("Aucun log corrélé à la trace " + traceId));

    String correlatedSpanId = OtlpCaptureServer.spanId(correlatedLog);
    assertThat(traceId).hasSize(32);
    assertThat(correlatedSpanId).hasSize(16);
    assertThat(OTLP.spans())
        .anySatisfy(span -> {
          assertThat(span.serviceName()).isEqualTo("unify-backend");
          assertThat(OtlpCaptureServer.traceId(span.span())).isEqualTo(traceId);
          assertThat(OtlpCaptureServer.spanId(span.span())).isEqualTo(correlatedSpanId);
        });
    assertThat(correlatedLog.getSeverityText()).isEqualTo("INFO");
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
