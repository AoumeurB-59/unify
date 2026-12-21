package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.domain.Person;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetPersonUseCaseTest {

  private final FakePersonRepository repository = new FakePersonRepository();
  private final GetPersonUseCase useCase = new GetPersonUseCase(repository);

  @Test
  void returnsExistingPerson() {
    Person person =
        Person.create("Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null);
    repository.add(person);

    assertThat(useCase.get(person.id())).isSameAs(person);
  }

  @Test
  void throwsWhenPersonDoesNotExist() {
    UUID id = UUID.fromString("00000000-0000-0000-0000-000000000404");

    assertThatThrownBy(() -> useCase.get(id))
        .isInstanceOf(PersonNotFoundException.class)
        .hasMessageContaining(id.toString());
  }
}
