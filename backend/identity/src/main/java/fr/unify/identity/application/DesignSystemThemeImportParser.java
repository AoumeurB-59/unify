package fr.unify.identity.application;

/**
 * Port sortant d'inspection de l'enveloppe JSON d'un thème importé. L'implémentation relève de
 * l'infrastructure afin que le cas d'usage et le domaine restent indépendants de la bibliothèque de
 * sérialisation. L'implémentation ne lève pas d'exception de format : elle retourne les erreurs de
 * configuration stables.
 */
public interface DesignSystemThemeImportParser {

  /** Taille maximale de la configuration sérialisée normalisée, en caractères. */
  int CONFIG_MAX_LENGTH = 65_536;

  /** Inspecte le corps brut de la requête d'import ; ne lève pas d'exception de format. */
  DesignSystemThemeImportPayload parse(String rawBody);
}
