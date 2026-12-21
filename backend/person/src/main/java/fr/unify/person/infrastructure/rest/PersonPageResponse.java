package fr.unify.person.infrastructure.rest;

import fr.unify.person.application.PageResult;
import fr.unify.person.domain.Person;
import java.util.List;

/** Page de Personnes renvoyée par l'API. */
public record PersonPageResponse(
    List<PersonResponse> items, int page, int size, long totalElements, int totalPages) {

  static PersonPageResponse from(PageResult<Person> result) {
    List<PersonResponse> items = result.items().stream().map(PersonResponse::from).toList();
    return new PersonPageResponse(
        items, result.page(), result.size(), result.totalElements(), result.totalPages());
  }
}
