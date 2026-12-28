package fr.unify.identity.application;

/**
 * Champs bruts d'un import multipart de police, avant validation applicative. Chaque champ est
 * facultatif afin que la validation stable puisse signaler précisément les champs manquants.
 */
public record DesignSystemFontUpload(String key, String label, String category, byte[] content) {

  public DesignSystemFontUpload {
    content = content == null ? null : content.clone();
  }

  @Override
  public byte[] content() {
    return content == null ? null : content.clone();
  }
}
