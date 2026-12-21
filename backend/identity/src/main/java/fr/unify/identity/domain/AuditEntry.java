package fr.unify.identity.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Écriture d'audit (ADR 0030) : trace en ajout seul d'une action sensible, chaînée à l'entrée
 * précédente par son hachage. La personne référencée est désignée par un identifiant pseudonymisé
 * pour rester lisible après purge RGPD (ADR 0027).
 */
public record AuditEntry(
    UUID id,
    long sequence,
    Instant occurredAt,
    String actor,
    AuditEventType eventType,
    String personPseudonym,
    String correlationId,
    Map<String, String> details,
    String previousHash,
    String hash) {

  public AuditEntry {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(occurredAt, "occurredAt");
    requireNonBlank(actor, "actor");
    Objects.requireNonNull(eventType, "eventType");
    requireNonBlank(correlationId, "correlationId");
    Objects.requireNonNull(details, "details");
    requireNonBlank(hash, "hash");
    details = Collections.unmodifiableMap(new TreeMap<>(details));
  }

  /**
   * Crée une nouvelle entrée et calcule son hachage à partir du hachage de l'entrée précédente
   * ({@code null} pour la première entrée de la chaîne).
   */
  public static AuditEntry create(
      UUID id,
      Instant occurredAt,
      String actor,
      AuditEventType eventType,
      String personPseudonym,
      String correlationId,
      Map<String, String> details,
      String previousHash) {
    String normalizedPreviousHash =
        previousHash == null || previousHash.isBlank() ? null : previousHash;
    String hash =
        AuditHashChain.hash(
            normalizedPreviousHash,
            id,
            occurredAt,
            actor,
            eventType,
            personPseudonym,
            correlationId,
            details);
    return new AuditEntry(
        id,
        0L,
        occurredAt,
        actor,
        eventType,
        personPseudonym,
        correlationId,
        details,
        normalizedPreviousHash,
        hash);
  }

  /** Reconstitue une entrée lue depuis la persistance (hachage et séquence déjà calculés). */
  public static AuditEntry reconstitute(
      UUID id,
      long sequence,
      Instant occurredAt,
      String actor,
      AuditEventType eventType,
      String personPseudonym,
      String correlationId,
      Map<String, String> details,
      String previousHash,
      String hash) {
    return new AuditEntry(
        id,
        sequence,
        occurredAt,
        actor,
        eventType,
        personPseudonym,
        correlationId,
        details,
        previousHash,
        hash);
  }

  /** Retourne la même entrée avec la séquence attribuée par la persistance. */
  public AuditEntry withSequence(long assignedSequence) {
    return new AuditEntry(
        id,
        assignedSequence,
        occurredAt,
        actor,
        eventType,
        personPseudonym,
        correlationId,
        details,
        previousHash,
        hash);
  }

  /** Recalcule le hachage attendu à partir des champs actuellement portés par l'entrée. */
  public String recalculateHash() {
    return AuditHashChain.hash(
        previousHash, id, occurredAt, actor, eventType, personPseudonym, correlationId, details);
  }

  private static void requireNonBlank(String value, String name) {
    Objects.requireNonNull(value, name);
    if (value.isBlank()) {
      throw new IllegalArgumentException("Le champ " + name + " ne peut pas être vide");
    }
  }
}
