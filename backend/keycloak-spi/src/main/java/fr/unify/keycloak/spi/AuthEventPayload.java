package fr.unify.keycloak.spi;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Événement d'authentification normalisé, prêt à être envoyé à l'endpoint interne du backend. */
public record AuthEventPayload(
    String eventId,
    String eventType,
    String subject,
    Instant occurredAt,
    Map<String, String> details) {

  public AuthEventPayload {
    Objects.requireNonNull(eventType, "eventType");
    Objects.requireNonNull(occurredAt, "occurredAt");
    details = details == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(details));
  }

  /** Sérialise l'événement en JSON sans dépendre de la bibliothèque JSON embarquée par Keycloak. */
  public String toJson() {
    StringBuilder json = new StringBuilder();
    json.append('{');
    appendField(json, "eventId", eventId).append(',');
    appendField(json, "eventType", eventType).append(',');
    appendField(json, "subject", subject).append(',');
    appendField(json, "occurredAt", occurredAt.toString()).append(',');
    json.append("\"details\":{");
    boolean first = true;
    for (Map.Entry<String, String> entry : details.entrySet()) {
      if (!first) {
        json.append(',');
      }
      first = false;
      appendField(json, entry.getKey(), entry.getValue());
    }
    json.append("}}");
    return json.toString();
  }

  private static StringBuilder appendField(StringBuilder json, String name, String value) {
    json.append('"').append(escape(name)).append("\":");
    if (value == null) {
      json.append("null");
    } else {
      json.append('"').append(escape(value)).append('"');
    }
    return json;
  }

  private static String escape(String value) {
    StringBuilder escaped = new StringBuilder(value.length());
    for (int index = 0; index < value.length(); index++) {
      char character = value.charAt(index);
      switch (character) {
        case '"' -> escaped.append("\\\"");
        case '\\' -> escaped.append("\\\\");
        case '\n' -> escaped.append("\\n");
        case '\r' -> escaped.append("\\r");
        case '\t' -> escaped.append("\\t");
        case '\b' -> escaped.append("\\b");
        case '\f' -> escaped.append("\\f");
        default -> {
          if (character < 0x20) {
            escaped.append(String.format("\\u%04x", (int) character));
          } else {
            escaped.append(character);
          }
        }
      }
    }
    return escaped.toString();
  }
}
