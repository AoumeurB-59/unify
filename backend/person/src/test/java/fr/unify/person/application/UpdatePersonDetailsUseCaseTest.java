package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonAnonymizedException;
import fr.unify.person.domain.PersonUpdate;
import fr.unify.person.domain.PersonValidationException;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UpdatePersonDetailsUseCaseTest {

  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000199");

  private final FakePersonRepository repository = new FakePersonRepository();
  private final UpdatePersonDetailsUseCase useCase = new UpdatePersonDetailsUseCase(repository);

  private Person existingPerson() {
    Person person =
        Person.create(
            "Dupont",
            "Marie",
            LocalDate.of(1990, 5, 12),
            "marie.dupont@example.test",
            "0612345678");
    repository.add(person);
    return person;
  }

  @Test
  void updatesEditableFieldsAndPersistsEffectiveChange() {
    Person original = existingPerson();

    PersonUpdate result =
        useCase.update(
            original.id(), new UpdatePerson(" Martin ", "Claire", LocalDate.of(1990, 5, 12), null));

    assertThat(result.changedFields()).containsExactly("lastName", "firstName", "phone");
    assertThat(result.person().id()).isEqualTo(original.id());
    assertThat(result.person().lastName()).isEqualTo("Martin");
    assertThat(result.person().firstName()).isEqualTo("Claire");
    assertThat(result.person().phone()).isNull();
    assertThat(result.person().birthDate()).isEqualTo(LocalDate.of(1990, 5, 12));
    assertThat(result.person().email()).isEqualTo("marie.dupont@example.test");
    assertThat(repository.savedEmails()).containsExactly("marie.dupont@example.test");
    Person stored = repository.findById(original.id()).orElseThrow();
    assertThat(stored.lastName()).isEqualTo("Martin");
    assertThat(stored.phone()).isNull();
  }

  @Test
  void updatesBirthDateAndPreservesEmail() {
    Person original = existingPerson();

    PersonUpdate result =
        useCase.update(
            original.id(),
            new UpdatePerson("Dupont", "Marie", LocalDate.of(1991, 6, 15), "0612345678"));

    assertThat(result.changedFields()).containsExactly("birthDate");
    assertThat(result.person().birthDate()).isEqualTo(LocalDate.of(1991, 6, 15));
    assertThat(result.person().email()).isEqualTo("marie.dupont@example.test");
    assertThat(repository.savedEmails()).containsExactly("marie.dupont@example.test");
  }

  @Test
  void doesNotSaveWhenNothingChanges() {
    Person original = existingPerson();

    PersonUpdate result =
        useCase.update(
            original.id(),
            new UpdatePerson(" Dupont ", "Marie", LocalDate.of(1990, 5, 12), "0612345678"));

    assertThat(result.changedFields()).isEmpty();
    assertThat(result.person()).isSameAs(original);
    assertThat(repository.savedEmails()).isEmpty();
  }

  @Test
  void refusesUnknownPerson() {
    assertThatThrownBy(() ->
            useCase.update(
                MISSING_PERSON_ID,
                new UpdatePerson("Martin", "Claire", LocalDate.of(1990, 5, 12), null)))
        .isInstanceOf(PersonNotFoundException.class);
    assertThat(repository.savedEmails()).isEmpty();
  }

  @Test
  void refusesAnonymizedPersonWithoutSaving() {
    Person anonymized = existingPerson().anonymize();
    repository.add(anonymized);

    assertThatThrownBy(() ->
            useCase.update(
                anonymized.id(),
                new UpdatePerson("Martin", "Claire", LocalDate.of(1990, 5, 12), null)))
        .isInstanceOf(PersonAnonymizedException.class);
    assertThat(repository.savedEmails()).isEmpty();
  }

  @Test
  void propagatesValidationErrorsWithoutSaving() {
    Person original = existingPerson();

    assertThatThrownBy(() ->
            useCase.update(
                original.id(), new UpdatePerson(" ", "Claire", LocalDate.of(1990, 5, 12), null)))
        .isInstanceOf(PersonValidationException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(repository.findById(original.id()).orElseThrow().lastName()).isEqualTo("Dupont");
  }
}
