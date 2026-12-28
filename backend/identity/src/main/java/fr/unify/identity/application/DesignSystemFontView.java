package fr.unify.identity.application;

import fr.unify.identity.domain.BuiltInDesignSystemFonts;
import fr.unify.identity.domain.DesignSystemFont;
import java.util.Objects;

/**
 * Vue de lecture d'une police du catalogue du design system, livrée ou importée. Les champs {@code
 * sha256} et {@code byteSize} sont renseignés pour les polices importées uniquement.
 */
public record DesignSystemFontView(
    String key,
    String label,
    String category,
    boolean builtIn,
    String version,
    String sha256,
    Integer byteSize) {

  public DesignSystemFontView {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(category, "category");
    Objects.requireNonNull(version, "version");
  }

  public static DesignSystemFontView fromBuiltIn(BuiltInDesignSystemFonts.Descriptor font) {
    Objects.requireNonNull(font, "font");
    return new DesignSystemFontView(
        font.key(), font.label(), font.category(), true, font.version(), null, null);
  }

  public static DesignSystemFontView fromImported(DesignSystemFont font) {
    Objects.requireNonNull(font, "font");
    return new DesignSystemFontView(
        font.key(),
        font.label(),
        font.category(),
        false,
        font.version(),
        font.sha256(),
        font.byteSize());
  }
}
