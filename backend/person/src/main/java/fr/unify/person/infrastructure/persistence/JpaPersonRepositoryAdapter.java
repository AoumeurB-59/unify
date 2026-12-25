package fr.unify.person.infrastructure.persistence;

import fr.unify.person.application.DuplicatePersonEmailException;
import fr.unify.person.application.PageResult;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/** Adaptateur JPA du port de persistance des Personnes. */
@Repository
public class JpaPersonRepositoryAdapter implements PersonRepository {

  private static final String EMAIL_UNIQUE_CONSTRAINT = "uq_persons_email";

  private final SpringDataPersonRepository repository;

  public JpaPersonRepositoryAdapter(SpringDataPersonRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  @Override
  public Person save(Person person) {
    try {
      return repository.saveAndFlush(PersonEntity.from(person)).toDomain();
    } catch (DataIntegrityViolationException exception) {
      if (isEmailUniqueViolation(exception)) {
        throw new DuplicatePersonEmailException(person.email());
      }
      throw exception;
    }
  }

  @Override
  public Optional<Person> findById(UUID id) {
    return repository.findById(id).map(PersonEntity::toDomain);
  }

  @Override
  public List<Person> findAll() {
    return repository.findAll().stream().map(PersonEntity::toDomain).toList();
  }

  @Override
  public Optional<Person> findByEmail(String email) {
    return repository.findByEmail(email).map(PersonEntity::toDomain);
  }

  @Override
  public boolean existsByEmail(String email) {
    return repository.existsByEmail(email);
  }

  @Override
  public PageResult<Person> findAll(int page, int size, String search) {
    Pageable pageable =
        PageRequest.of(
            page,
            size,
            Sort.by(Sort.Order.asc("lastName"), Sort.Order.asc("firstName"), Sort.Order.asc("id")));
    Page<PersonEntity> result =
        search == null
            ? repository.findAll(pageable)
            : repository.search(toPattern(search), pageable);
    List<Person> items = result.getContent().stream().map(PersonEntity::toDomain).toList();
    return new PageResult<>(items, page, size, result.getTotalElements(), result.getTotalPages());
  }

  private static boolean isEmailUniqueViolation(Throwable exception) {
    Throwable current = exception;
    while (current != null) {
      String message = current.getMessage();
      if (message != null && message.contains(EMAIL_UNIQUE_CONSTRAINT)) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }

  private static String toPattern(String search) {
    String escaped =
        search.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
    return "%" + escaped + "%";
  }
}
