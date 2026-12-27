package fr.unify.identity.application;

import fr.unify.identity.domain.DesignSystemTheme;
import java.util.List;

/** Port sortant du catalogue des thèmes du design system (table {@code design_system_themes}). */
public interface DesignSystemThemeRepository {

  /** Retourne tous les thèmes du catalogue, livrés et importés. */
  List<DesignSystemTheme> findAll();

  /** Indique si un thème du catalogue porte ce libellé, sans tenir compte de la casse. */
  boolean existsByLabelIgnoreCase(String label);

  /**
   * Enregistre un nouveau thème importé. Lève {@link ThemeLabelAlreadyExistsException} si le
   * libellé est déjà utilisé (contrainte unique insensible à la casse).
   */
  void save(DesignSystemTheme theme);
}
