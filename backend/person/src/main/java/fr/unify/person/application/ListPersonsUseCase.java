package fr.unify.person.application;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonValidationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Cas d'usage de liste paginée et de recherche des Personnes. */
public final class ListPersonsUseCase {

  public static final int MAX_PAGE_SIZE = 100;

  private final PersonRepository repository;

  public ListPersonsUseCase(PersonRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  public PageResult<Person> list(int page, int size, String search) {
    List<PersonFieldError> errors = new ArrayList<>();
    if (page < 0) {
      errors.add(new PersonFieldError("page", PersonFieldError.OUT_OF_RANGE));
    }
    if (size < 1 || size > MAX_PAGE_SIZE) {
      errors.add(new PersonFieldError("size", PersonFieldError.OUT_OF_RANGE));
    }
    if (!errors.isEmpty()) {
      throw new PersonValidationException(errors);
    }
    String normalizedSearch = search == null || search.isBlank() ? null : search.trim();
    return repository.findAll(page, size, normalizedSearch);
  }
}
