package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Génère le code technique immuable d'un Profil personnalisé à partir de son nom français (ADR
 * 0043) : slug ASCII en majuscules {@code A-Z0-9_}, 50 caractères maximum, suffixé en cas de
 * collision ou de conflit avec un code intégré réservé.
 */
final class ProfileCodeGenerator {

  static final int MAX_CODE_LENGTH = 50;
  private static final String FALLBACK_CODE = "PROFIL";

  private ProfileCodeGenerator() {}

  static String generate(String nameFr, Predicate<String> unavailable) {
    Objects.requireNonNull(nameFr, "nameFr");
    Objects.requireNonNull(unavailable, "unavailable");
    String base = baseCode(nameFr);
    String candidate = base;
    int suffix = 2;
    while (isReserved(candidate) || unavailable.test(candidate)) {
      candidate = withSuffix(base, suffix);
      suffix++;
    }
    return candidate;
  }

  static String baseCode(String nameFr) {
    String ascii =
        Normalizer.normalize(nameFr.trim(), Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "")
            .replace("œ", "OE")
            .replace("Œ", "OE")
            .replace("æ", "AE")
            .replace("Æ", "AE")
            .toUpperCase(Locale.ROOT)
            .replaceAll("[^A-Z0-9]+", "_")
            .replaceAll("^_+|_+$", "");
    if (ascii.isEmpty()) {
      ascii = FALLBACK_CODE;
    }
    return truncate(ascii, MAX_CODE_LENGTH);
  }

  private static boolean isReserved(String code) {
    return Profile.CANONICAL_CODES.contains(code);
  }

  private static String withSuffix(String base, int suffix) {
    String suffixPart = "_" + suffix;
    String prefix = truncate(base, MAX_CODE_LENGTH - suffixPart.length());
    return prefix + suffixPart;
  }

  private static String truncate(String value, int maxLength) {
    if (value.length() <= maxLength) {
      return value;
    }
    return value.substring(0, maxLength).replaceAll("_+$", "");
  }
}
