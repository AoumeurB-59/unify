package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.DesignSystemThemeFieldError;
import fr.unify.identity.application.DesignSystemThemeImportParser;
import fr.unify.identity.application.DesignSystemThemeImportPayload;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Inspecte l'enveloppe JSON d'un thème importé avec Jackson : objet racine, libellé brut,
 * configuration objet non nulle, {@code schemaVersion} entier égal à 1 s'il est présent, et taille
 * de la sérialisation normalisée bornée à {@value DesignSystemThemeImportParser#CONFIG_MAX_LENGTH}
 * caractères.
 */
@Component
public class JacksonDesignSystemThemeImportParser implements DesignSystemThemeImportParser {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Override
  public DesignSystemThemeImportPayload parse(String rawBody) {
    JsonNode root = readTree(rawBody);
    if (root == null || !root.isObject()) {
      return invalidEnvelope();
    }
    String label = label(root);
    JsonNode config = root.get("config");
    if (config == null || !config.isObject()) {
      return invalidConfig(label);
    }
    return inspectConfig(label, config);
  }

  private static DesignSystemThemeImportPayload inspectConfig(String label, JsonNode config) {
    String serialized = writeConfig(config);
    if (serialized == null) {
      return invalidConfig(label);
    }
    List<DesignSystemThemeFieldError> errors = new ArrayList<>();
    if (!validSchemaVersion(config)) {
      errors.add(
          new DesignSystemThemeFieldError(
              DesignSystemThemeFieldError.CONFIG,
              DesignSystemThemeFieldError.UNSUPPORTED_SCHEMA_VERSION));
    }
    if (serialized.length() > DesignSystemThemeImportParser.CONFIG_MAX_LENGTH) {
      errors.add(
          new DesignSystemThemeFieldError(
              DesignSystemThemeFieldError.CONFIG, DesignSystemThemeFieldError.TOO_LONG));
    }
    return new DesignSystemThemeImportPayload(label, errors.isEmpty() ? serialized : null, errors);
  }

  private static boolean validSchemaVersion(JsonNode config) {
    JsonNode schemaVersion = config.get("schemaVersion");
    if (schemaVersion == null) {
      return true;
    }
    return schemaVersion.isIntegralNumber()
        && schemaVersion.bigIntegerValue().equals(BigInteger.ONE);
  }

  private static String label(JsonNode root) {
    JsonNode node = root.get("label");
    return node != null && node.isString() ? node.asString() : null;
  }

  private static JsonNode readTree(String rawBody) {
    if (rawBody == null || rawBody.isBlank()) {
      return null;
    }
    try {
      return JSON.readTree(rawBody);
    } catch (RuntimeException exception) {
      return null;
    }
  }

  private static String writeConfig(JsonNode configNode) {
    try {
      return JSON.writeValueAsString(configNode);
    } catch (RuntimeException exception) {
      return null;
    }
  }

  private static DesignSystemThemeImportPayload invalidConfig(String label) {
    return new DesignSystemThemeImportPayload(
        label,
        null,
        List.of(
            new DesignSystemThemeFieldError(
                DesignSystemThemeFieldError.CONFIG,
                DesignSystemThemeFieldError.INVALID_THEME_CONFIG)));
  }

  private static DesignSystemThemeImportPayload invalidEnvelope() {
    return invalidConfig(null);
  }
}
