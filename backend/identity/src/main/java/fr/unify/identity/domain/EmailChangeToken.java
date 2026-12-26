package fr.unify.identity.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Jeton reçu lors de la confirmation publique d'un changement d'e-mail (ADR 0040). Seule
 * l'empreinte SHA-256 hexadécimale est comparée à celle enregistrée par le worker ; le jeton en
 * clair n'est jamais persisté ni journalisé.
 */
public final class EmailChangeToken {

  /** Longueur maximale acceptée pour un jeton transmis dans le corps de la confirmation. */
  public static final int MAX_LENGTH = 512;

  private EmailChangeToken() {}

  /** Retourne l'empreinte SHA-256 hexadécimale minuscule du jeton fourni. */
  public static String hash(String rawToken) {
    Objects.requireNonNull(rawToken, "rawToken");
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponible", exception);
    }
  }
}
