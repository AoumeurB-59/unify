package fr.unify.identity.application;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;

/**
 * Correspondance libre d'une recherche avec l'identité d'une Personne : identifiant UUID, nom,
 * prénom ou nom complet, sans distinction de casse, d'accents ni d'ordre nom/prénom.
 */
public final class PersonSearchMatcher {

  private PersonSearchMatcher() {}

  public static boolean matches(PersonSummary person, String query) {
    Objects.requireNonNull(person, "person");
    String term = normalize(query);
    if (term.isEmpty()) {
      return false;
    }
    if (term.replace("-", "")
        .equals(person.id().toString().replace("-", "").toLowerCase(Locale.ROOT))) {
      return true;
    }
    String firstName = normalize(person.firstName());
    String lastName = normalize(person.lastName());
    String compactTerm = term.replace(" ", "");
    String compactName = firstName + lastName;
    return firstName.contains(term)
        || lastName.contains(term)
        || (firstName + " " + lastName).trim().contains(term)
        || (lastName + " " + firstName).trim().contains(term)
        || (compactTerm.length() >= 2 && compactName.contains(compactTerm));
  }

  static String normalize(String value) {
    if (value == null) {
      return "";
    }
    String decomposed = Normalizer.normalize(value, Normalizer.Form.NFD);
    return decomposed
        .replaceAll("\\p{M}+", "")
        .toLowerCase(Locale.ROOT)
        .trim()
        .replaceAll("\\s+", " ");
  }
}
