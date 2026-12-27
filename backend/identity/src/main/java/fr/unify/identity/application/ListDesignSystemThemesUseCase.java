package fr.unify.identity.application;

import fr.unify.identity.domain.DesignSystemTheme;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Cas d'usage de consultation du catalogue des thèmes du design system (ADR 0041). Le catalogue
 * public est lisible sans authentification ; la liste d'administration exige la permission {@code
 * identity/design-system/READ}. Les thèmes sont toujours ordonnés thèmes livrés puis importés,
 * chacun trié par libellé.
 */
public final class ListDesignSystemThemesUseCase {

  private static final Comparator<DesignSystemTheme> THEME_ORDER =
      Comparator.comparing((DesignSystemTheme theme) -> !theme.builtIn())
          .thenComparing(DesignSystemTheme::label, String.CASE_INSENSITIVE_ORDER)
          .thenComparing(DesignSystemTheme::key);

  private final DesignSystemThemeRepository themes;
  private final AuthorizationPort authorization;

  public ListDesignSystemThemesUseCase(
      DesignSystemThemeRepository themes, AuthorizationPort authorization) {
    this.themes = Objects.requireNonNull(themes, "themes");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  /** Catalogue public, accessible sans authentification. */
  public DesignSystemThemeCatalogView publicCatalog() {
    List<DesignSystemTheme> sorted = sortedThemes();
    String defaultThemeKey =
        sorted.stream()
            .filter(DesignSystemTheme::isDefault)
            .map(DesignSystemTheme::key)
            .findFirst()
            .orElse(null);
    return new DesignSystemThemeCatalogView(defaultThemeKey, sorted);
  }

  /**
   * Liste d'administration du catalogue ; exige la permission {@code identity/design-system/READ}.
   * Exposée pour l'écran d'administration (ticket 02 du lot).
   */
  public List<DesignSystemTheme> listForAdministration() {
    authorization.require(IdentityPermissions.DESIGN_SYSTEM_READ);
    return sortedThemes();
  }

  private List<DesignSystemTheme> sortedThemes() {
    return themes.findAll().stream().sorted(THEME_ORDER).toList();
  }
}
