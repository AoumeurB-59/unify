package fr.unify.person.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.person.application.CreatePersonUseCase;
import fr.unify.person.application.GetPersonUseCase;
import fr.unify.person.application.ListPersonsUseCase;
import fr.unify.person.application.PageResult;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PersonConfigurationTest {

  private final PersonConfiguration configuration = new PersonConfiguration();
  private final PersonRepository repository =
      new PersonRepository() {
        @Override
        public Person save(Person person) {
          return person;
        }

        @Override
        public Optional<Person> findById(UUID id) {
          return Optional.empty();
        }

        @Override
        public boolean existsByEmail(String email) {
          return false;
        }

        @Override
        public PageResult<Person> findAll(int page, int size, String search) {
          return new PageResult<>(java.util.List.of(), page, size, 0, 0);
        }
      };

  @Test
  void exposesPersonUseCases() {
    assertThat(configuration.createPersonUseCase(repository))
        .isInstanceOf(CreatePersonUseCase.class);
    assertThat(configuration.getPersonUseCase(repository)).isInstanceOf(GetPersonUseCase.class);
    assertThat(configuration.listPersonsUseCase(repository)).isInstanceOf(ListPersonsUseCase.class);
  }
}
