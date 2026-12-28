package fr.unify.identity.application;

import fr.unify.identity.domain.DesignSystemTheme;
import java.util.List;
import java.util.Optional;

/** Port sortant du catalogue des thèmes du design system (table {@code design_system_themes}). */
public interface DesignSystemThemeRepository {

  /** Retourne tous les thèmes du catalogue, livrés et importés. */
  List<DesignSystemTheme> findAll();

  /** Retourne un thème du catalogue par sa clé, s'il existe. */
  Optional<DesignSystemTheme> findByKey(String key);

  /** Retourne le thème désigné par défaut du catalogue, s'il existe. */
  Optional<DesignSystemTheme> findDefault();

  /** Indique si un thème du catalogue porte ce libellé, sans tenir compte de la casse. */
  boolean existsByLabelIgnoreCase(String label);

  /**
   * Indique si au moins un thème stocké du catalogue, valide ou non, référence cette clé de police
   * dans l'un des champs de typographie ({@code latin}, {@code arabic} ou {@code mono}).
   */
  boolean referencesFontKey(String fontKey);

  /**
   * Enregistre un nouveau thème importé. Lève {@link ThemeLabelAlreadyExistsException} si le
   * libellé est déjà utilisé (contrainte unique insensible à la casse).
   */
  void save(DesignSystemTheme theme);

  /**
   * Désigne un thème existant comme unique thème par défaut en retirant d'abord l'indicateur de
   * l'ancien défaut, dans la transaction de l'appelant (index unique partiel sur {@code
   * is_default}). Lève {@link DesignSystemThemeNotFoundException} si la clé n'existe pas.
   */
  void setDefault(String key);

  /**
   * Supprime un thème non défaut par sa clé, qu'il soit livré ou importé. Retourne {@code true} si
   * une ligne a été supprimée, {@code false} si aucun thème ne porte cette clé ou si le thème est
   * le thème par défaut.
   */
  boolean deleteByKey(String key);
}
