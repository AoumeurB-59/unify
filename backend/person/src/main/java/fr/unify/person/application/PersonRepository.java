package fr.unify.person.application;

import fr.unify.person.domain.Person;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port sortant de persistance des Personnes. */
public interface PersonRepository {

  Person save(Person person);

  Optional<Person> findById(UUID id);

  /** Retourne toutes les Personnes, sans pagination. */
  List<Person> findAll();

  Optional<Person> findByEmail(String email);

  boolean existsByEmail(String email);

  /**
   * Liste paginée et triée (nom, prénom, identifiant), filtrée par une recherche insensible à la
   * casse sur le nom, le prénom ou l'e-mail lorsque {@code search} est non nul.
   */
  PageResult<Person> findAll(int page, int size, String search);
}
