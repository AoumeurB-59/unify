package fr.unify.identity.domain;

import java.util.Objects;

/** Fichier binaire d'une police importée avec ses métadonnées. */
public record DesignSystemFontFile(DesignSystemFont font, byte[] content) {

  public DesignSystemFontFile {
    Objects.requireNonNull(font, "font");
    Objects.requireNonNull(content, "content");
    if (content.length == 0) {
      throw new IllegalArgumentException("Le contenu du fichier de police ne peut pas être vide");
    }
    content = content.clone();
  }

  @Override
  public byte[] content() {
    return content.clone();
  }
}
