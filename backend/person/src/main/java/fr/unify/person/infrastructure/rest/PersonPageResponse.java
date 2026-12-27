package fr.unify.person.infrastructure.rest;

import fr.unify.person.application.PageResult;
import fr.unify.person.domain.Person;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Page de Personnes renvoyée par l'API. */
@Schema(description = "Page de Personnes.")
public record PersonPageResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<PersonResponse> items,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) int page,
    @Schema(minimum = "1", maximum = "100", requiredMode = Schema.RequiredMode.REQUIRED) int size,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) long totalElements,
    @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) int totalPages) {

  static PersonPageResponse from(PageResult<Person> result) {
    List<PersonResponse> items =
        result.items().stream().map(person -> PersonResponse.from(person, null)).toList();
    return new PersonPageResponse(
        items, result.page(), result.size(), result.totalElements(), result.totalPages());
  }
}
