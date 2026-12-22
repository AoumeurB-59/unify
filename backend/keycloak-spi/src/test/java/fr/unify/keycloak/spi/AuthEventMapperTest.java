package fr.unify.keycloak.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.keycloak.events.Event;
import org.keycloak.events.EventType;

class AuthEventMapperTest {

  private static Event event(EventType type) {
    Event event = new Event();
    event.setId("event-id");
    event.setType(type);
    event.setTime(Instant.parse("2026-12-22T10:15:30.123Z").toEpochMilli());
    event.setUserId("subject-1");
    event.setClientId("unify-web");
    event.setIpAddress("192.0.2.20");
    return event;
  }

  @Test
  void mapsSuccessfulLoginWithTechnicalDetails() {
    Event event = event(EventType.LOGIN);
    event.setDetails(Map.of("auth_method", "openid-connect"));

    AuthEventPayload payload = AuthEventMapper.from(event).orElseThrow();

    assertThat(payload.eventId()).isEqualTo("event-id");
    assertThat(payload.eventType()).isEqualTo("LOGIN_SUCCEEDED");
    assertThat(payload.subject()).isEqualTo("subject-1");
    assertThat(payload.occurredAt()).isEqualTo(Instant.parse("2026-12-22T10:15:30.123Z"));
    assertThat(payload.details())
        .containsEntry("clientId", "unify-web")
        .containsEntry("ipAddress", "192.0.2.20")
        .containsEntry("authMethod", "openid-connect");
  }

  @Test
  void mapsRecoveryCodeLoginToRecoveryCodeUsed() {
    Event event = event(EventType.LOGIN);
    event.setDetails(Map.of("credential_type", "recovery-authn-codes"));

    AuthEventPayload payload = AuthEventMapper.from(event).orElseThrow();

    assertThat(payload.eventType()).isEqualTo("RECOVERY_CODE_USED");
    assertThat(payload.details()).containsEntry("credentialType", "recovery-authn-codes");
  }

  @Test
  void mapsFailedLoginWithErrorAndAllowsUnknownSubject() {
    Event event = event(EventType.LOGIN_ERROR);
    event.setUserId(null);
    event.setError("INVALID_USER_CREDENTIALS");

    AuthEventPayload payload = AuthEventMapper.from(event).orElseThrow();

    assertThat(payload.eventType()).isEqualTo("LOGIN_FAILED");
    assertThat(payload.subject()).isNull();
    assertThat(payload.details()).containsEntry("error", "INVALID_USER_CREDENTIALS");
  }

  @Test
  void mapsEventsWithoutSubjectOrDetailsAndDefaultsMissingTime() {
    Event event = event(EventType.LOGIN_ERROR);
    event.setUserId("   ");
    event.setClientId(null);
    event.setIpAddress(null);
    event.setDetails(null);
    event.setTime(0);

    AuthEventPayload payload = AuthEventMapper.from(event).orElseThrow();

    assertThat(payload.subject()).isNull();
    assertThat(payload.details()).isEmpty();
    assertThat(payload.occurredAt()).isBeforeOrEqualTo(Instant.now());
    assertThat(AuthEventMapper.from(new Event())).isEmpty();
  }

  @Test
  void mapsMfaAndPasswordResetEvents() {
    assertThat(AuthEventMapper.from(event(EventType.UPDATE_TOTP)).orElseThrow().eventType())
        .isEqualTo("MFA_ENABLED");
    assertThat(AuthEventMapper.from(event(EventType.REMOVE_TOTP)).orElseThrow().eventType())
        .isEqualTo("MFA_DISABLED");
    assertThat(AuthEventMapper.from(event(EventType.UPDATE_PASSWORD)).orElseThrow().eventType())
        .isEqualTo("PASSWORD_RESET");
  }

  @Test
  void ignoresEventsOutsideAuthenticationAuditScope() {
    assertThat(AuthEventMapper.from(event(EventType.LOGOUT))).isEmpty();
    assertThat(AuthEventMapper.from(event(EventType.REFRESH_TOKEN))).isEmpty();
    assertThat(AuthEventMapper.from(event(EventType.REGISTER))).isEmpty();
    assertThat(AuthEventMapper.from(null)).isEmpty();
  }
}
