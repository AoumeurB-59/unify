package fr.unify.identity.domain;

import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Police importée du design system : clé stable, libellé affiché, catégorie, empreinte SHA-256 du
 * fichier et taille réelle en octets. Seules les métadonnées sont portées par le domaine ; le
 * contenu binaire relève de l'adaptateur de persistance.
 */
public record DesignSystemFont(
    String key, String label, String category, String sha256, int byteSize) {

  public static final int KEY_MAX_LENGTH = 100;
  public static final int LABEL_MAX_LENGTH = 100;
  public static final int VERSION_LENGTH = 12;
  public static final String CATEGORY_LATIN = "latin";
  public static final String CATEGORY_ARABIC = "arabic";
  public static final String CATEGORY_MONO = "mono";
  public static final Set<String> CATEGORIES =
      Set.of(CATEGORY_LATIN, CATEGORY_ARABIC, CATEGORY_MONO);
  public static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
  private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]*$");
  private static final Pattern SHA256_PATTERN = Pattern.compile("^[0-9a-f]{64}$");

  public DesignSystemFont {
    Objects.requireNonNull(key, "key");
    if (key.length() > KEY_MAX_LENGTH || !KEY_PATTERN.matcher(key).matches()) {
      throw new IllegalArgumentException(
          "La clé de la police doit respecter ^[a-z0-9][a-z0-9-]*$ et au plus "
              + KEY_MAX_LENGTH
              + " caractères");
    }
    Objects.requireNonNull(label, "label");
    label = label.trim();
    if (label.isEmpty() || label.length() > LABEL_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Le libellé de la police doit contenir de 1 à " + LABEL_MAX_LENGTH + " caractères");
    }
    Objects.requireNonNull(category, "category");
    if (!CATEGORIES.contains(category)) {
      throw new IllegalArgumentException("La catégorie de la police doit être parmi " + CATEGORIES);
    }
    Objects.requireNonNull(sha256, "sha256");
    if (!SHA256_PATTERN.matcher(sha256).matches()) {
      throw new IllegalArgumentException(
          "L'empreinte SHA-256 doit contenir 64 caractères hexadécimaux");
    }
    if (byteSize <= 0 || byteSize > MAX_FILE_BYTES) {
      throw new IllegalArgumentException(
          "La taille du fichier de police doit être comprise entre 1 et " + MAX_FILE_BYTES);
    }
  }

  /** Préfixe de l'empreinte SHA-256 utilisé pour versionner l'URL publique du fichier. */
  public String version() {
    return sha256.substring(0, VERSION_LENGTH);
  }
}
