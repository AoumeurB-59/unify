package fr.unify.identity.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Profil applicable à un Compte utilisateur, chargé depuis la base (ADR 0043). Les cinq Profils
 * intégrés conservent leurs codes réservés ; un Profil personnalisé porte un code généré. Les codes
 * des Profils portés par un Compte utilisateur restent des chaînes.
 */
public record Profile(
    String code,
    String nameFr,
    String nameAr,
    String nameEn,
    String descriptionFr,
    String descriptionAr,
    String descriptionEn,
    ProfileColor color,
    boolean mfaRequired,
    Instant createdAt) {

  public static final String ADMINISTRATEUR = "ADMINISTRATEUR";
  public static final String PERSONNEL_ADMINISTRATIF = "PERSONNEL_ADMINISTRATIF";
  public static final String INTERVENANT = "INTERVENANT";
  public static final String ELEVE_ADHERENT = "ELEVE_ADHERENT";
  public static final String PARENT_RESPONSABLE_LEGAL = "PARENT_RESPONSABLE_LEGAL";

  /** Ordre canonique des cinq Profils intégrés (puis les Profils personnalisés par création). */
  public static final List<String> CANONICAL_CODES =
      List.of(
          ADMINISTRATEUR,
          PERSONNEL_ADMINISTRATIF,
          INTERVENANT,
          ELEVE_ADHERENT,
          PARENT_RESPONSABLE_LEGAL);

  public Profile {
    requireNonBlank(code, "code");
    requireNonBlank(nameFr, "nameFr");
    requireNonBlank(nameAr, "nameAr");
    requireNonBlank(nameEn, "nameEn");
    Objects.requireNonNull(color, "color");
    Objects.requireNonNull(createdAt, "createdAt");
  }

  /** Indique si le Profil est l'un des cinq Profils intégrés livrés avec l'application. */
  public boolean builtIn() {
    return CANONICAL_CODES.contains(code);
  }

  /** Indique si le Profil est entièrement figé : seul l'Administrateur l'est (ADR 0043). */
  public boolean immutable() {
    return ADMINISTRATEUR.equals(code);
  }

  private static void requireNonBlank(String value, String name) {
    Objects.requireNonNull(value, name);
    if (value.isBlank()) {
      throw new IllegalArgumentException("Le champ " + name + " d'un Profil ne peut pas être vide");
    }
  }
}
