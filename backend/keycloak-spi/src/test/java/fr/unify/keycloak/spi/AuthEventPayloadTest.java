package fr.unify.keycloak.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuthEventPayloadTest {

  @Test
  void serializesAllFieldsAndEscapesSpecialCharacters() {
    AuthEventPayload payload =
        new AuthEventPayload(
            "evt-1",
            "LOGIN_FAILED",
            "subject-1",
            Instant.parse("2026-12-22T10:15:30Z"),
            Map.of(
                "backslash", "a\\b",
                "quote", "a\"b",
                "return", "a\rb",
                "newline", "a\nb",
                "tab", "a\tb",
                "backspace", "a\bb",
                "formfeed", "a\fb",
                "control", "a\u0001b"));

    String json = payload.toJson();

    assertThat(json)
        .startsWith(
            "{\"eventId\":\"evt-1\",\"eventType\":\"LOGIN_FAILED\",\"subject\":\"subject-1\",")
        .contains("\"occurredAt\":\"2026-12-22T10:15:30Z\"")
        .contains("\"backslash\":\"a\\\\b\"")
        .contains("\"quote\":\"a\\\"b\"")
        .contains("\"return\":\"a\\rb\"")
        .contains("\"newline\":\"a\\nb\"")
        .contains("\"tab\":\"a\\tb\"")
        .contains("\"backspace\":\"a\\bb\"")
        .contains("\"formfeed\":\"a\\fb\"")
        .contains("\"control\":\"a\\u0001b\"");
  }

  @Test
  void serializesNullFieldsEmptyDetails() {
    AuthEventPayload payload =
        new AuthEventPayload(
            null, "LOGIN_SUCCEEDED", null, Instant.parse("2026-12-22T10:15:30Z"), null);

    String json = payload.toJson();

    assertThat(json)
        .contains("\"eventId\":null")
        .contains("\"subject\":null")
        .contains("\"details\":{}");
    assertThat(payload.details()).isEmpty();
  }
}
