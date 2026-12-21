package fr.unify.identity.infrastructure.audit;

import fr.unify.identity.application.CorrelationIdPort;
import io.opentelemetry.api.trace.Span;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;

/**
 * Corrèle les écritures d'audit à la trace OpenTelemetry courante (trace_id), avec repli sur les
 * entrées MDC de corrélation puis sur un identifiant généré hors requête tracée.
 */
public final class TraceContextCorrelationIdAdapter implements CorrelationIdPort {

  private static final List<String> MDC_KEYS = List.of("trace_id", "traceId");

  private final Supplier<String> spanTraceId;

  public TraceContextCorrelationIdAdapter() {
    this(() -> Span.current().getSpanContext().getTraceId());
  }

  TraceContextCorrelationIdAdapter(Supplier<String> spanTraceId) {
    this.spanTraceId = Objects.requireNonNull(spanTraceId, "spanTraceId");
  }

  @Override
  public String currentCorrelationId() {
    String traceId = spanTraceId.get();
    if (isUsable(traceId)) {
      return traceId;
    }
    for (String key : MDC_KEYS) {
      String value = MDC.get(key);
      if (isUsable(value)) {
        return value;
      }
    }
    return UUID.randomUUID().toString();
  }

  private static boolean isUsable(String value) {
    if (value == null || value.isBlank()) {
      return false;
    }
    for (int index = 0; index < value.length(); index++) {
      if (value.charAt(index) != '0') {
        return true;
      }
    }
    return false;
  }
}
