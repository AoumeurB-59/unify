package fr.unify.identity.application;

import fr.unify.identity.domain.DesignSystemFontFile;
import java.util.Objects;

/**
 * Cas d'usage public de récupération du fichier binaire d'une police importée. Une clé inconnue ou
 * celle d'une police livrée (non stockée en base) est signalée par {@link
 * DesignSystemFontNotFoundException}.
 */
public final class GetDesignSystemFontFileUseCase {

  private final DesignSystemFontRepository fonts;

  public GetDesignSystemFontFileUseCase(DesignSystemFontRepository fonts) {
    this.fonts = Objects.requireNonNull(fonts, "fonts");
  }

  public DesignSystemFontFile getFile(String key) {
    Objects.requireNonNull(key, "key");
    return fonts.findFileByKey(key).orElseThrow(() -> new DesignSystemFontNotFoundException(key));
  }
}
