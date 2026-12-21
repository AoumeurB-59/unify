package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import java.time.Instant;

/** Critères de consultation paginée du journal d'audit (période, type d'événement, personne). */
public record AuditLogQuery(
    int page,
    int size,
    Instant from,
    Instant to,
    AuditEventType eventType,
    String personPseudonym) {}
