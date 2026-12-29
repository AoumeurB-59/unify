package fr.unify.identity.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Règles d'ensemble des codes de Profils portés par un Compte utilisateur : le Profil self-service
 * « Élève / Adhérent » est toujours présent et les codes sont triés dans l'ordre canonique des
 * Profils intégrés puis par ordre alphabétique pour les Profils personnalisés.
 */
public final class ProfileCodes {

  private ProfileCodes() {}

  /** Normalise les codes : retire les doublons, ajoute toujours Élève / Adhérent et trie. */
  public static Set<String> normalize(Collection<String> rawCodes) {
    Objects.requireNonNull(rawCodes, "rawCodes");
    Set<String> present = new LinkedHashSet<>();
    for (String code : rawCodes) {
      String normalized = normalizeCode(code);
      present.add(normalized);
    }
    present.add(Profile.ELEVE_ADHERENT);
    List<String> ordered = new ArrayList<>();
    for (String builtIn : Profile.CANONICAL_CODES) {
      if (present.contains(builtIn)) {
        ordered.add(builtIn);
      }
    }
    Set<String> custom = new TreeSet<>();
    for (String code : present) {
      if (!Profile.CANONICAL_CODES.contains(code)) {
        custom.add(code);
      }
    }
    ordered.addAll(custom);
    return Collections.unmodifiableSet(new LinkedHashSet<>(ordered));
  }

  public static String normalizeCode(String rawCode) {
    Objects.requireNonNull(rawCode, "code");
    String trimmed = rawCode.trim();
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException("Le code d'un Profil ne peut pas être vide");
    }
    return trimmed;
  }
}
