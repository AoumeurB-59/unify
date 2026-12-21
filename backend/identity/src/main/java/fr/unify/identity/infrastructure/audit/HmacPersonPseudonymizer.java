package fr.unify.identity.infrastructure.audit;

import fr.unify.identity.application.PersonPseudonymizer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pseudonymise une Personne par HMAC-SHA256 de son identifiant avec une clé secrète (ADR 0027, ADR
 * 0030) : l'identifiant pseudonymisé est stable pour filtrage et reste non réversible sans la clé.
 */
public final class HmacPersonPseudonymizer implements PersonPseudonymizer {

  private static final String ALGORITHM = "HmacSHA256";

  private final byte[] key;

  public HmacPersonPseudonymizer(String key) {
    if (key == null || key.isBlank()) {
      throw new IllegalArgumentException(
          "La clé de pseudonymisation du journal d'audit est requise (UNIFY_AUDIT_PSEUDONYM_KEY)");
    }
    this.key = key.getBytes(StandardCharsets.UTF_8);
  }

  @Override
  public String pseudonymize(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(new SecretKeySpec(key, ALGORITHM));
      byte[] digest = mac.doFinal(personId.toString().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (GeneralSecurityException exception) {
      throw new IllegalStateException("HMAC-SHA256 indisponible", exception);
    }
  }
}
