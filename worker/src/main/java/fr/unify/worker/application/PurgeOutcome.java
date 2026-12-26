package fr.unify.worker.application;

/** Nombre de lignes purgées par le traitement périodique de rétention. */
public record PurgeOutcome(
    int connectionHistoryDeleted, int technicalLogsDeleted, int emailChangeRequestsDeleted) {}
