package fr.unify.worker.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Jeton de vérification d'un changement d'e-mail : aléatoire fort de 256 bits encodé en base64url
 * (sans remplissage) et empreinte SHA-256 hexadécimale conservée en base (ADR 0040). Le jeton en
 * clair n'est jamais persisté ni journalisé.
 */
public final class EmailChangeToken {

  private static final int TOKEN_BYTES = 32;
  private static final SecureRandom RANDOM = new SecureRandom();

  private EmailChangeToken() {}

  /** Génère un jeton aléatoire cryptographiquement fort de 256 bits. */
  public static String generate() {
    byte[] bytes = new byte[TOKEN_BYTES];
    RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /** Retourne l'empreinte SHA-256 hexadécimale (minuscules) du jeton fourni. */
  public static String hash(String token) {
    Objects.requireNonNull(token, "token");
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponible", exception);
    }
  }
}
