package fr.unify.person.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.unify.person.application.DuplicatePersonEmailException;
import fr.unify.person.application.PageResult;
import fr.unify.person.domain.Person;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

class JpaPersonRepositoryAdapterTest {

  private final SpringDataPersonRepository springRepository =
      mock(SpringDataPersonRepository.class);
  private final JpaPersonRepositoryAdapter adapter =
      new JpaPersonRepositoryAdapter(springRepository);

  @Test
  void savesAndMapsPerson() {
    Person person =
        Person.create(
            "Dupont",
            "Marie",
            LocalDate.of(1990, 5, 12),
            "marie.dupont@example.test",
            "0612345678");
    when(springRepository.saveAndFlush(any(PersonEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    Person saved = adapter.save(person);

    assertThat(saved.id()).isEqualTo(person.id());
    assertThat(saved.lastName()).isEqualTo("Dupont");
    assertThat(saved.firstName()).isEqualTo("Marie");
    assertThat(saved.birthDate()).isEqualTo(LocalDate.of(1990, 5, 12));
    assertThat(saved.email()).isEqualTo("marie.dupont@example.test");
    assertThat(saved.phone()).isEqualTo("0612345678");
  }

  @Test
  void translatesEmailUniqueViolationToDuplicateException() {
    Person person =
        Person.create("Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null);
    when(springRepository.saveAndFlush(any(PersonEntity.class)))
        .thenThrow(
            new DataIntegrityViolationException(
                "could not execute statement",
                new RuntimeException(
                    "ERROR: duplicate key value violates unique constraint \"uq_persons_email\"")));

    assertThatThrownBy(() -> adapter.save(person))
        .isInstanceOf(DuplicatePersonEmailException.class);
  }

  @Test
  void rethrowsOtherIntegrityViolations() {
    Person person =
        Person.create("Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null);
    DataIntegrityViolationException failure =
        new DataIntegrityViolationException(
            "violation", new RuntimeException("contrainte ck_persons_email_normalized"));
    when(springRepository.saveAndFlush(any(PersonEntity.class))).thenThrow(failure);

    assertThatThrownBy(() -> adapter.save(person)).isSameAs(failure);
  }

  @Test
  void findsById() {
    Person person =
        Person.create("Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null);
    when(springRepository.findById(person.id())).thenReturn(Optional.of(PersonEntity.from(person)));

    assertThat(adapter.findById(person.id()))
        .get()
        .extracting(Person::email)
        .isEqualTo("marie@example.test");
    assertThat(adapter.findById(UUID.randomUUID())).isEmpty();
  }

  @Test
  void delegatesEmailExistence() {
    when(springRepository.existsByEmail("marie@example.test")).thenReturn(true);

    assertThat(adapter.existsByEmail("marie@example.test")).isTrue();
  }

  @Test
  void findsByEmail() {
    Person person =
        Person.create("Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null);
    when(springRepository.findByEmail("marie@example.test"))
        .thenReturn(Optional.of(PersonEntity.from(person)));

    assertThat(adapter.findByEmail("marie@example.test"))
        .get()
        .extracting(Person::id)
        .isEqualTo(person.id());
    assertThat(adapter.findByEmail("inconnu@example.test")).isEmpty();
  }

  @Test
  void listsWithoutSearchAsMappedPage() {
    Person person =
        Person.create("Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null);
    Page<PersonEntity> page =
        new PageImpl<>(List.of(PersonEntity.from(person)), PageRequest.of(0, 2), 3);
    when(springRepository.findAll(any(Pageable.class))).thenReturn(page);

    PageResult<Person> result = adapter.findAll(0, 2, null);

    assertThat(result.items()).extracting(Person::email).containsExactly("marie@example.test");
    assertThat(result.page()).isZero();
    assertThat(result.size()).isEqualTo(2);
    assertThat(result.totalElements()).isEqualTo(3);
    assertThat(result.totalPages()).isEqualTo(2);
    verify(springRepository).findAll(any(Pageable.class));
    verify(springRepository, never()).search(anyString(), any(Pageable.class));
  }

  @Test
  void searchesAsMappedPage() {
    Person person =
        Person.create("Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null);
    Page<PersonEntity> page =
        new PageImpl<>(List.of(PersonEntity.from(person)), PageRequest.of(1, 10), 11);
    when(springRepository.search(anyString(), any(Pageable.class))).thenReturn(page);

    PageResult<Person> result = adapter.findAll(1, 10, "dupont");

    assertThat(result.items()).extracting(Person::lastName).containsExactly("Dupont");
    assertThat(result.page()).isEqualTo(1);
    assertThat(result.totalElements()).isEqualTo(11);
    assertThat(result.totalPages()).isEqualTo(2);
    verify(springRepository).search(anyString(), any(Pageable.class));
    verify(springRepository, never()).findAll(any(Pageable.class));
  }
}
