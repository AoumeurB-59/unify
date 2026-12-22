package fr.unify.keycloak.spi;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.keycloak.events.Event;
import org.keycloak.events.EventType;

/**
 * Traduit les événements Keycloak retenus par le lot 1 (ADR 0034) en événements d'authentification
 * normalisés : connexions réussies et échouées, activation/désactivation MFA, utilisation d'un code
 * de secours et réinitialisation du mot de passe.
 */
final class AuthEventMapper {

  static final String LOGIN_SUCCEEDED = "LOGIN_SUCCEEDED";
  static final String LOGIN_FAILED = "LOGIN_FAILED";
  static final String MFA_ENABLED = "MFA_ENABLED";
  static final String MFA_DISABLED = "MFA_DISABLED";
  static final String RECOVERY_CODE_USED = "RECOVERY_CODE_USED";
  static final String PASSWORD_RESET = "PASSWORD_RESET";
  private static final String RECOVERY_CODE_CREDENTIAL_TYPE = "recovery-authn-codes";

  private AuthEventMapper() {}

  static Optional<AuthEventPayload> from(Event event) {
    if (event == null || event.getType() == null) {
      return Optional.empty();
    }
    Map<String, String> rawDetails = event.getDetails() == null ? Map.of() : event.getDetails();
    String credentialType = rawDetails.get("credential_type");
    String mappedType = mapType(event.getType(), credentialType);
    if (mappedType == null) {
      return Optional.empty();
    }
    Map<String, String> details = new LinkedHashMap<>();
    putIfPresent(details, "clientId", event.getClientId());
    putIfPresent(details, "ipAddress", event.getIpAddress());
    putIfPresent(details, "error", event.getError());
    putIfPresent(details, "authMethod", rawDetails.get("auth_method"));
    putIfPresent(details, "credentialType", credentialType);
    Instant occurredAt =
        event.getTime() > 0 ? Instant.ofEpochMilli(event.getTime()) : Instant.now();
    return Optional.of(
        new AuthEventPayload(
            event.getId(), mappedType, blankToNull(event.getUserId()), occurredAt, details));
  }

  private static String mapType(EventType type, String credentialType) {
    return switch (type) {
      case LOGIN ->
          RECOVERY_CODE_CREDENTIAL_TYPE.equals(credentialType)
              ? RECOVERY_CODE_USED
              : LOGIN_SUCCEEDED;
      case LOGIN_ERROR -> LOGIN_FAILED;
      case UPDATE_TOTP -> MFA_ENABLED;
      case REMOVE_TOTP -> MFA_DISABLED;
      case UPDATE_PASSWORD -> PASSWORD_RESET;
      default -> null;
    };
  }

  private static void putIfPresent(Map<String, String> details, String key, String value) {
    if (value != null && !value.isBlank()) {
      details.put(key, value);
    }
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}
