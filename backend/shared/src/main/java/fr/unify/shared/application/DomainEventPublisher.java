package fr.unify.shared.application;

/** Port sortant de publication d'événements de domaine, implémenté par l'adaptateur outbox. */
public interface DomainEventPublisher {

  /**
   * Publie un événement de domaine dans la transaction active du cas d'usage ; l'adaptateur outbox
   * écrit dans la même transaction (aucune double écriture, ADR 0036).
   */
  void publish(DomainEvent event);
}
