package fr.unify.identity.application;

import java.util.Objects;
import java.util.Set;

/**
 * Filtre de recherche libre du journal d'audit résolu en sujets d'acteurs et pseudonymes de
 * Personnes cibles. Des ensembles vides signifient que la recherche est active mais ne correspond à
 * aucune Personne (aucune écriture ne doit être retournée).
 */
public record AuditPersonSearch(Set<String> actorSubjects, Set<String> personPseudonyms) {

  public AuditPersonSearch {
    actorSubjects = Set.copyOf(Objects.requireNonNull(actorSubjects, "actorSubjects"));
    personPseudonyms = Set.copyOf(Objects.requireNonNull(personPseudonyms, "personPseudonyms"));
  }
}
