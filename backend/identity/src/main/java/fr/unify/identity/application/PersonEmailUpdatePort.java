package fr.unify.identity.application;

import java.util.UUID;

/**
 * Port sortant de changement de l'adresse e-mail d'une Personne dans le cadre de la confirmation
 * publique d'un changement vérifié (ADR 0040). L'unicité et l'état d'anonymisation sont contrôlés
 * avant l'appel ; la Personne refuse elle-même toute réintroduction sur une Personne anonymisée.
 */
public interface PersonEmailUpdatePort {

  void updateEmail(UUID personId, String email);
}
