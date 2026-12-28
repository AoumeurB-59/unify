package fr.unify.identity.domain;

import java.util.List;
import java.util.Objects;

/**
 * Catalogue des polices livrées avec le build Web. Elles sont listées dans le catalogue public et
 * la liste d'administration mais ne sont ni stockées en base ni servies par l'endpoint de fichier.
 */
public final class BuiltInDesignSystemFonts {

  /** Descripteur d'une police livrée : clé, libellé, catégorie et version fixe de cache. */
  public record Descriptor(String key, String label, String category, String version) {}

  private static final String BUILT_IN_VERSION = "1";

  private static final List<Descriptor> ALL =
      List.of(
          new Descriptor("geist", "Geist", DesignSystemFont.CATEGORY_LATIN, BUILT_IN_VERSION),
          new Descriptor("inter", "Inter", DesignSystemFont.CATEGORY_LATIN, BUILT_IN_VERSION),
          new Descriptor(
              "ibm-plex-sans-arabic",
              "IBM Plex Sans Arabic",
              DesignSystemFont.CATEGORY_ARABIC,
              BUILT_IN_VERSION),
          new Descriptor(
              "noto-sans-arabic",
              "Noto Sans Arabic",
              DesignSystemFont.CATEGORY_ARABIC,
              BUILT_IN_VERSION),
          new Descriptor("cairo", "Cairo", DesignSystemFont.CATEGORY_ARABIC, BUILT_IN_VERSION),
          new Descriptor(
              "geist-mono", "Geist Mono", DesignSystemFont.CATEGORY_MONO, BUILT_IN_VERSION));

  private BuiltInDesignSystemFonts() {}

  /** Liste immuable des polices livrées. */
  public static List<Descriptor> all() {
    return ALL;
  }

  /** Indique si une clé appartient aux polices livrées. */
  public static boolean containsKey(String key) {
    Objects.requireNonNull(key, "key");
    return ALL.stream().anyMatch(font -> font.key().equals(key));
  }

  /** Indique si un libellé appartient aux polices livrées, sans tenir compte de la casse. */
  public static boolean containsLabelIgnoreCase(String label) {
    Objects.requireNonNull(label, "label");
    return ALL.stream().anyMatch(font -> font.label().equalsIgnoreCase(label));
  }
}
