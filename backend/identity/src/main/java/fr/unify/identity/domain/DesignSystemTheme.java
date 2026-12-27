package fr.unify.identity.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Thème du design system (ADR 0041) : clé stable, libellé affiché, indicateurs thème livré et thème
 * par défaut, et document JSON de surcharge du schéma v1 sérialisé en objet JSON.
 *
 * <p>La configuration est conservée sous forme de texte JSON dans le domaine afin de ne pas y
 * introduire de dépendance à une bibliothèque de sérialisation ; sa validation d'enveloppe et sa
 * normalisation relèvent de l'infrastructure.
 */
public record DesignSystemTheme(
    String key, String label, boolean builtIn, boolean isDefault, String config) {

  public static final int KEY_MAX_LENGTH = 100;
  public static final int LABEL_MAX_LENGTH = 100;
  private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]*$");

  public DesignSystemTheme {
    Objects.requireNonNull(key, "key");
    if (key.length() > KEY_MAX_LENGTH || !KEY_PATTERN.matcher(key).matches()) {
      throw new IllegalArgumentException(
          "La clé du thème doit respecter ^[a-z0-9][a-z0-9-]*$ et au plus "
              + KEY_MAX_LENGTH
              + " caractères");
    }
    Objects.requireNonNull(label, "label");
    label = label.trim();
    if (label.isEmpty() || label.length() > LABEL_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Le libellé du thème doit contenir de 1 à " + LABEL_MAX_LENGTH + " caractères");
    }
    Objects.requireNonNull(config, "config");
    if (config.isBlank()) {
      throw new IllegalArgumentException("La configuration du thème ne peut pas être vide");
    }
  }
}
