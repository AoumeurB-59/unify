package fr.unify.app;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.opentelemetry.proto.collector.logs.v1.ExportLogsServiceRequest;
import io.opentelemetry.proto.collector.metrics.v1.ExportMetricsServiceRequest;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceRequest;
import io.opentelemetry.proto.common.v1.KeyValue;
import io.opentelemetry.proto.logs.v1.LogRecord;
import io.opentelemetry.proto.logs.v1.ResourceLogs;
import io.opentelemetry.proto.metrics.v1.ResourceMetrics;
import io.opentelemetry.proto.trace.v1.ResourceSpans;
import io.opentelemetry.proto.trace.v1.Span;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class OtlpCaptureServer implements AutoCloseable {

  record CapturedSpan(String serviceName, Span span) {}

  record CapturedLog(String serviceName, LogRecord logRecord) {}

  record CapturedMetric(String serviceName, String name) {}

  private final HttpServer server;
  private final ExecutorService executor = Executors.newCachedThreadPool();
  private final List<CapturedSpan> spans = new CopyOnWriteArrayList<>();
  private final List<CapturedLog> logs = new CopyOnWriteArrayList<>();
  private final List<CapturedMetric> metrics = new CopyOnWriteArrayList<>();

  OtlpCaptureServer() {
    try {
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    } catch (IOException exception) {
      throw new IllegalStateException(
          "Impossible de démarrer le collecteur OTLP de test", exception);
    }
    server.createContext("/", this::handle);
    server.setExecutor(executor);
    server.start();
  }

  String endpoint() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  List<CapturedSpan> spans() {
    return List.copyOf(spans);
  }

  List<CapturedLog> logs() {
    return List.copyOf(logs);
  }

  List<CapturedMetric> metrics() {
    return List.copyOf(metrics);
  }

  static String traceId(Span span) {
    return HexFormat.of().formatHex(span.getTraceId().toByteArray());
  }

  static String spanId(Span span) {
    return HexFormat.of().formatHex(span.getSpanId().toByteArray());
  }

  static String traceId(LogRecord logRecord) {
    return HexFormat.of().formatHex(logRecord.getTraceId().toByteArray());
  }

  static String spanId(LogRecord logRecord) {
    return HexFormat.of().formatHex(logRecord.getSpanId().toByteArray());
  }

  private void handle(HttpExchange exchange) throws IOException {
    try {
      String path = exchange.getRequestURI().getPath();
      byte[] body = exchange.getRequestBody().readAllBytes();
      capture(path, body);
      exchange.getResponseHeaders().add("Content-Type", "application/x-protobuf");
      exchange.sendResponseHeaders(200, -1);
    } finally {
      exchange.close();
    }
  }

  private void capture(String path, byte[] body) throws IOException {
    switch (path) {
      case "/v1/traces" -> captureTraces(body);
      case "/v1/logs" -> captureLogs(body);
      case "/v1/metrics" -> captureMetrics(body);
      default -> {
        // Les autres chemins ne font pas partie du contrat OTLP attendu.
      }
    }
  }

  private void captureTraces(byte[] body) throws IOException {
    ExportTraceServiceRequest request = ExportTraceServiceRequest.parseFrom(body);
    for (ResourceSpans resourceSpans : request.getResourceSpansList()) {
      String serviceName = serviceName(resourceSpans.getResource().getAttributesList());
      resourceSpans
          .getScopeSpansList()
          .forEach(scopeSpans ->
              scopeSpans
                  .getSpansList()
                  .forEach(span -> spans.add(new CapturedSpan(serviceName, span))));
    }
  }

  private void captureLogs(byte[] body) throws IOException {
    ExportLogsServiceRequest request = ExportLogsServiceRequest.parseFrom(body);
    for (ResourceLogs resourceLogs : request.getResourceLogsList()) {
      String serviceName = serviceName(resourceLogs.getResource().getAttributesList());
      resourceLogs
          .getScopeLogsList()
          .forEach(scopeLogs ->
              scopeLogs
                  .getLogRecordsList()
                  .forEach(logRecord -> logs.add(new CapturedLog(serviceName, logRecord))));
    }
  }

  private void captureMetrics(byte[] body) throws IOException {
    ExportMetricsServiceRequest request = ExportMetricsServiceRequest.parseFrom(body);
    for (ResourceMetrics resourceMetrics : request.getResourceMetricsList()) {
      String serviceName = serviceName(resourceMetrics.getResource().getAttributesList());
      resourceMetrics
          .getScopeMetricsList()
          .forEach(scopeMetrics ->
              scopeMetrics
                  .getMetricsList()
                  .forEach(
                      metric -> metrics.add(new CapturedMetric(serviceName, metric.getName()))));
    }
  }

  private static String serviceName(List<KeyValue> attributes) {
    return attributes.stream()
        .filter(attribute -> attribute.getKey().equals("service.name"))
        .map(attribute -> attribute.getValue().getStringValue())
        .findFirst()
        .orElse("");
  }

  @Override
  public void close() {
    server.stop(0);
    executor.shutdownNow();
  }
}
