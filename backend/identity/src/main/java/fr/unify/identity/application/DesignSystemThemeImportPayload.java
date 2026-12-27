package fr.unify.identity.application;

import java.util.List;

/**
 * Résultat de l'inspection de l'enveloppe JSON d'une demande d'import : libellé brut
 * (éventuellement absent ou d'un autre type), configuration normalisée en texte JSON objet, et
 * erreurs portant sur la configuration.
 */
public record DesignSystemThemeImportPayload(
    String label, String config, List<DesignSystemThemeFieldError> configErrors) {

  public DesignSystemThemeImportPayload {
    configErrors = List.copyOf(configErrors);
  }
}
