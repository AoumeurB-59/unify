package fr.unify.identity.infrastructure.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class TraceContextCorrelationIdAdapterTest {

  @AfterEach
  void clearMdc() {
    MDC.clear();
  }

  @Test
  void prefersActiveSpanTraceId() {
    MDC.put("trace_id", "mdc-trace");
    TraceContextCorrelationIdAdapter adapter =
        new TraceContextCorrelationIdAdapter(() -> "span-trace-id");

    assertThat(adapter.currentCorrelationId()).isEqualTo("span-trace-id");
  }

  @Test
  void fallsBackToMdcTraceIdWhenNoUsableSpan() {
    MDC.put("trace_id", "mdc-trace-id");

    assertThat(
            new TraceContextCorrelationIdAdapter(() -> "00000000000000000000000000000000")
                .currentCorrelationId())
        .isEqualTo("mdc-trace-id");
  }

  @Test
  void fallsBackToSecondMdcKeyThenGeneratedUuid() {
    MDC.put("traceId", "camel-trace-id");
    assertThat(new TraceContextCorrelationIdAdapter(() -> null).currentCorrelationId())
        .isEqualTo("camel-trace-id");

    MDC.clear();
    String generated = new TraceContextCorrelationIdAdapter(() -> "").currentCorrelationId();
    assertThat(UUID.fromString(generated)).isNotNull();
  }
}
