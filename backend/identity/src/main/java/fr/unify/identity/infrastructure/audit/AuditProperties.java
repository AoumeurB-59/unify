package fr.unify.identity.infrastructure.audit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Paramètres du journal d'audit. La clé de pseudonymisation des Personnes provient de
 * l'environnement ({@code UNIFY_AUDIT_PSEUDONYM_KEY}) et ne doit pas être partagée entre
 * environnements (ADR 0027, ADR 0030).
 */
@ConfigurationProperties(prefix = "unify.audit")
public record AuditProperties(String pseudonymKey) {}
