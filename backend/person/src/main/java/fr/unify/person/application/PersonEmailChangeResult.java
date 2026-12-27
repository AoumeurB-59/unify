package fr.unify.person.application;

import fr.unify.person.domain.Person;
import java.util.Objects;

/** Issue d'une demande de changement d'e-mail par l'administration. */
public sealed interface PersonEmailChangeResult {

  /** Personne avec Compte utilisateur : demande en attente créée ou remplacée (`202`). */
  record Pending(PendingEmailChangeView pending) implements PersonEmailChangeResult {
    public Pending {
      Objects.requireNonNull(pending, "pending");
    }
  }

  /** Personne avec Compte utilisateur : adresse identique à l'adresse actuelle (no-op `204`). */
  record NoChange() implements PersonEmailChangeResult {}

  /** Personne sans Compte utilisateur : e-mail mis à jour directement (fiche `200`). */
  record Direct(Person person) implements PersonEmailChangeResult {
    public Direct {
      Objects.requireNonNull(person, "person");
    }
  }
}
