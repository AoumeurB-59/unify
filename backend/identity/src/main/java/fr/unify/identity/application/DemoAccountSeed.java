package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import java.util.Objects;
import java.util.Set;

/**
 * Définition d'un Compte utilisateur fictif de démonstration : Personne à créer ou retrouver par
 * e-mail, et Profils à attribuer (le Profil self-service « Élève / Adhérent » est ajouté par le
 * domaine). Réservé aux profils de développement et de test.
 */
public record DemoAccountSeed(PersonDraft person, Set<Profile> profiles) {

  public DemoAccountSeed {
    Objects.requireNonNull(person, "person");
    if (profiles == null || profiles.isEmpty()) {
      throw new IllegalArgumentException(
          "Les Profils d'un compte de démonstration ne peuvent pas être vides");
    }
    profiles = Set.copyOf(profiles);
  }
}
