package fr.unify.identity.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Calcul du hachage d'une entrée du journal d'audit, chaîné au hachage de l'entrée précédente (ADR
 * 0030). L'encodage canonique est versionné et sans ambiguïté : chaque champ est préfixé par sa
 * longueur (ou {@code -1} pour {@code null}) et les détails sont triés par clé.
 */
public final class AuditHashChain {

  private static final String VERSION = "v1";

  private AuditHashChain() {}

  /**
   * Calcule le hachage SHA-256 (hexadécimal minuscule) d'une entrée.
   *
   * @param previousHash hachage de l'entrée précédente, {@code null} pour la première entrée
   */
  public static String hash(
      String previousHash,
      UUID id,
      Instant occurredAt,
      String actor,
      AuditEventType eventType,
      String personPseudonym,
      String correlationId,
      Map<String, String> details) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(eventType, "eventType");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(details, "details");

    StringBuilder canonical = new StringBuilder();
    appendField(canonical, VERSION);
    appendField(canonical, previousHash);
    appendField(canonical, id.toString());
    appendField(canonical, occurredAt.toString());
    appendField(canonical, actor);
    appendField(canonical, eventType.name());
    appendField(canonical, personPseudonym);
    appendField(canonical, correlationId);
    TreeMap<String, String> sortedDetails = new TreeMap<>(details);
    appendField(canonical, Integer.toString(sortedDetails.size()));
    for (Map.Entry<String, String> detail : sortedDetails.entrySet()) {
      appendField(canonical, detail.getKey());
      appendField(canonical, detail.getValue());
    }
    return sha256Hex(canonical.toString());
  }

  private static void appendField(StringBuilder canonical, String value) {
    if (value == null) {
      canonical.append("-1:;");
      return;
    }
    canonical.append(value.length()).append(':').append(value).append(';');
  }

  private static String sha256Hex(String input) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponible", exception);
    }
  }
}
