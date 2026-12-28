package fr.unify.identity.application;

import fr.unify.identity.domain.BuiltInDesignSystemFonts;
import fr.unify.identity.domain.DesignSystemFont;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Cas d'usage de consultation du catalogue des polices du design system : le catalogue public est
 * lisible sans authentification, la liste d'administration exige la permission {@code
 * identity/design-system/READ}. Les polices sont ordonnées livrées puis importées, chacune triée
 * par libellé puis clé.
 */
public final class ListDesignSystemFontsUseCase {

  private static final Comparator<DesignSystemFontView> FONT_ORDER =
      Comparator.comparing((DesignSystemFontView font) -> !font.builtIn())
          .thenComparing(DesignSystemFontView::label, String.CASE_INSENSITIVE_ORDER)
          .thenComparing(DesignSystemFontView::key);

  private final DesignSystemFontRepository fonts;
  private final AuthorizationPort authorization;

  public ListDesignSystemFontsUseCase(
      DesignSystemFontRepository fonts, AuthorizationPort authorization) {
    this.fonts = Objects.requireNonNull(fonts, "fonts");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  /** Polices du catalogue public, accessibles sans authentification. */
  public List<DesignSystemFontView> publicFonts() {
    return sortedFonts();
  }

  /**
   * Liste d'administration des polices ; exige la permission {@code identity/design-system/READ}.
   */
  public List<DesignSystemFontView> listForAdministration() {
    authorization.require(IdentityPermissions.DESIGN_SYSTEM_READ);
    return sortedFonts();
  }

  private List<DesignSystemFontView> sortedFonts() {
    List<DesignSystemFontView> views = new ArrayList<>();
    BuiltInDesignSystemFonts.all().stream()
        .map(DesignSystemFontView::fromBuiltIn)
        .forEach(views::add);
    List<DesignSystemFont> imported = fonts.findAll();
    imported.stream().map(DesignSystemFontView::fromImported).forEach(views::add);
    views.sort(FONT_ORDER);
    return List.copyOf(views);
  }
}
