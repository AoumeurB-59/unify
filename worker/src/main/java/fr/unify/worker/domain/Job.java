package fr.unify.worker.domain;

import java.util.Map;
import java.util.UUID;

/** Job revendiqué par le worker à partir de la table PostgreSQL {@code jobs} (ADR 0019). */
public record Job(
    UUID id,
    String type,
    String idempotencyKey,
    Map<String, String> payload,
    int attempts,
    int maxAttempts) {}
