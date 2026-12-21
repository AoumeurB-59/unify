package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonValidationException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FindOrCreatePersonUseCaseTest {

  private static final LocalDate BIRTH_DATE = LocalDate.of(1980, 1, 1);

  private final FakePersonRepository repository = new FakePersonRepository();
  private final FindOrCreatePersonUseCase useCase = new FindOrCreatePersonUseCase(repository);

  @Test
  void createsPersonWhenEmailIsUnknown() {
    Person created =
        useCase.findOrCreate(
            new NewPerson(
                " Admin ",
                " Premier ",
                BIRTH_DATE,
                " ADMIN.PREMIER@example.test ",
                " 0612345678 "));

    assertThat(created.lastName()).isEqualTo("Admin");
    assertThat(created.firstName()).isEqualTo("Premier");
    assertThat(created.email()).isEqualTo("admin.premier@example.test");
    assertThat(created.phone()).isEqualTo("0612345678");
    assertThat(repository.savedEmails()).containsExactly("admin.premier@example.test");
  }

  @Test
  void reusesExistingPersonFoundByNormalizedEmail() {
    Person existing =
        Person.create("AdminExistant", "Premier", BIRTH_DATE, "admin.premier@example.test", null);
    repository.add(existing);

    Person result =
        useCase.findOrCreate(
            new NewPerson("Autre", "Nom", BIRTH_DATE, " ADMIN.PREMIER@example.test ", null));

    assertThat(result.id()).isEqualTo(existing.id());
    assertThat(result.lastName()).isEqualTo("AdminExistant");
    assertThat(repository.savedEmails()).isEmpty();
  }

  @Test
  void rejectsInvalidPersonDataBeforeSaving() {
    assertThatThrownBy(() ->
            useCase.findOrCreate(new NewPerson("", "Premier", BIRTH_DATE, "pas-un-email", null)))
        .isInstanceOf(PersonValidationException.class);
    assertThat(repository.savedEmails()).isEmpty();
  }
}
