package fr.unify.identity.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.DesignSystemThemeFieldError;
import fr.unify.identity.application.DesignSystemThemeImportPayload;
import org.junit.jupiter.api.Test;

class JacksonDesignSystemThemeImportParserTest {

  private final JacksonDesignSystemThemeImportParser parser =
      new JacksonDesignSystemThemeImportParser();

  @Test
  void parsesAValidEnvelopeAndNormalizesTheConfig() {
    DesignSystemThemeImportPayload payload =
        parser.parse(
            """
            {"label": "Océan Perso", "config": {"schemaVersion": 1, "shape": {"radius": 0.5}}}
            """);

    assertThat(payload.label()).isEqualTo("Océan Perso");
    assertThat(payload.config()).contains("\"schemaVersion\":1").contains("\"radius\":0.5");
    assertThat(payload.configErrors()).isEmpty();
  }

  @Test
  void acceptsAnEmptyObjectConfigWithoutSchemaVersion() {
    DesignSystemThemeImportPayload payload = parser.parse("{\"label\":\"Minimal\",\"config\":{}}");

    assertThat(payload.label()).isEqualTo("Minimal");
    assertThat(payload.config()).isEqualTo("{}");
    assertThat(payload.configErrors()).isEmpty();
  }

  @Test
  void rejectsMissingBlankOrMalformedBody() {
    for (String body : new String[] {null, "", "   ", "pas du json", "[1, 2]", "\"texte\""}) {
      DesignSystemThemeImportPayload payload = parser.parse(body);

      assertThat(payload.label()).isNull();
      assertThat(payload.config()).isNull();
      assertThat(payload.configErrors())
          .containsExactly(
              new DesignSystemThemeFieldError(
                  DesignSystemThemeFieldError.CONFIG,
                  DesignSystemThemeFieldError.INVALID_THEME_CONFIG));
    }
  }

  @Test
  void rejectsMissingOrNonObjectConfigWhileKeepingTheLabel() {
    for (String body :
        new String[] {
          "{\"label\":\"Sans config\"}",
          "{\"label\":\"Null\",\"config\":null}",
          "{\"label\":\"Tableau\",\"config\":[]}",
          "{\"label\":\"Texte\",\"config\":\"#fff\"}",
          "{\"label\":\"Nombre\",\"config\":42}"
        }) {
      DesignSystemThemeImportPayload payload = parser.parse(body);

      assertThat(payload.config()).isNull();
      assertThat(payload.configErrors())
          .containsExactly(
              new DesignSystemThemeFieldError(
                  DesignSystemThemeFieldError.CONFIG,
                  DesignSystemThemeFieldError.INVALID_THEME_CONFIG));
    }
  }

  @Test
  void ignoresANonStringLabelAndLeavesItToTheUseCase() {
    DesignSystemThemeImportPayload payload = parser.parse("{\"label\": 42, \"config\": {}}");

    assertThat(payload.label()).isNull();
    assertThat(payload.config()).isEqualTo("{}");
    assertThat(payload.configErrors()).isEmpty();
  }

  @Test
  void rejectsAnySchemaVersionOtherThanTheIntegerOne() {
    for (String schemaVersion :
        new String[] {
          "2",
          "0",
          "\"1\"",
          "1.5",
          "1.0",
          "true",
          "null",
          "99999999999999999999",
          "18446744073709551617"
        }) {
      DesignSystemThemeImportPayload payload =
          parser.parse(
              "{\"label\":\"Version\",\"config\":{\"schemaVersion\":" + schemaVersion + "}}");

      assertThat(payload.config()).isNull();
      assertThat(payload.configErrors())
          .containsExactly(
              new DesignSystemThemeFieldError(
                  DesignSystemThemeFieldError.CONFIG,
                  DesignSystemThemeFieldError.UNSUPPORTED_SCHEMA_VERSION));
    }
  }

  @Test
  void rejectsAConfigWhoseSerializedFormExceedsTheMaximumLength() {
    String tooLong = "{\"label\":\"Long\",\"config\":{\"padding\":\"" + "x".repeat(65_536) + "\"}}";

    DesignSystemThemeImportPayload payload = parser.parse(tooLong);

    assertThat(payload.config()).isNull();
    assertThat(payload.configErrors())
        .containsExactly(
            new DesignSystemThemeFieldError(
                DesignSystemThemeFieldError.CONFIG, DesignSystemThemeFieldError.TOO_LONG));
  }

  @Test
  void acceptsAConfigWhoseSerializedFormIsAtMostTheMaximumLength() {
    String prefix = "{\"padding\":\"";
    String suffix = "\"}";
    String padding = "x".repeat(65_536 - prefix.length() - suffix.length());
    String exact = "{\"label\":\"Exact\",\"config\":" + prefix + padding + suffix + "}";

    DesignSystemThemeImportPayload payload = parser.parse(exact);

    assertThat(payload.configErrors()).isEmpty();
    assertThat(payload.config()).hasSize(65_536);
  }
}
