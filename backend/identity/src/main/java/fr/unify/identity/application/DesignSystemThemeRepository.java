package fr.unify.identity.application;

import fr.unify.identity.domain.DesignSystemTheme;
import java.util.List;

/** Port sortant du catalogue des thèmes du design system (table {@code design_system_themes}). */
public interface DesignSystemThemeRepository {

  /** Retourne tous les thèmes du catalogue, livrés et importés. */
  List<DesignSystemTheme> findAll();
}
