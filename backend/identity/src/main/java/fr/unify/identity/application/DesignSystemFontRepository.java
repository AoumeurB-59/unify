package fr.unify.identity.application;

import fr.unify.identity.domain.DesignSystemFont;
import fr.unify.identity.domain.DesignSystemFontFile;
import java.util.List;
import java.util.Optional;

/**
 * Port sortant du catalogue des polices importées du design system (table {@code
 * design_system_fonts}).
 */
public interface DesignSystemFontRepository {

  /** Retourne les métadonnées de toutes les polices importées, triées par libellé puis clé. */
  List<DesignSystemFont> findAll();

  /** Retourne les métadonnées d'une police importée par sa clé, si elle existe. */
  Optional<DesignSystemFont> findByKey(String key);

  /** Retourne le fichier binaire et les métadonnées d'une police importée, si elle existe. */
  Optional<DesignSystemFontFile> findFileByKey(String key);

  /** Indique si une police importée porte cette clé. */
  boolean existsByKey(String key);

  /** Indique si une police importée porte ce libellé, sans tenir compte de la casse. */
  boolean existsByLabelIgnoreCase(String label);

  /**
   * Enregistre une police importée et son contenu binaire. Lève {@link
   * FontKeyAlreadyExistsException} ou {@link FontLabelAlreadyExistsException} en cas de collision.
   */
  void save(DesignSystemFont font, byte[] content);

  /**
   * Supprime une police importée par sa clé. Retourne {@code true} si une ligne a été supprimée,
   * {@code false} si aucune police ne porte cette clé.
   */
  boolean deleteByKey(String key);
}
