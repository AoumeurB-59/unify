package fr.unify.identity.application;

import fr.unify.identity.domain.DesignSystemTheme;
import java.util.List;

/**
 * Vue de lecture du catalogue public des thèmes du design system : clé du thème par défaut
 * (facultative si aucun défaut n'est désigné) et thèmes triés.
 */
public record DesignSystemThemeCatalogView(String defaultThemeKey, List<DesignSystemTheme> themes) {

  public DesignSystemThemeCatalogView {
    themes = List.copyOf(themes);
  }
}
