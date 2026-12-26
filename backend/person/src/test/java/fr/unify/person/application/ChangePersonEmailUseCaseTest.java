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

class ChangePersonEmailUseCaseTest {

  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000198");

  private final FakePersonRepository repository = new FakePersonRepository();
  private final ChangePersonEmailUseCase useCase = new ChangePersonEmailUseCase(repository);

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
  void changesNormalizedEmailAndPersistsOnlyThatField() {
    Person original = existingPerson();

    PersonUpdate result = useCase.changeEmail(original.id(), " Nouvelle@Example.TEST ");

    assertThat(result.changedFields()).containsExactly("email");
    assertThat(result.person().email()).isEqualTo("nouvelle@example.test");
    assertThat(result.person().lastName()).isEqualTo("Dupont");
    assertThat(result.person().phone()).isEqualTo("0612345678");
    assertThat(repository.savedEmails()).containsExactly("nouvelle@example.test");
    assertThat(repository.findById(original.id()).orElseThrow().email())
        .isEqualTo("nouvelle@example.test");
  }

  @Test
  void doesNotSaveWhenEmailIsUnchanged() {
    Person original = existingPerson();

    PersonUpdate result = useCase.changeEmail(original.id(), " MARIE.DUPONT@example.TEST ");

    assertThat(result.changedFields()).isEmpty();
    assertThat(result.person()).isSameAs(original);
    assertThat(repository.savedEmails()).isEmpty();
  }

  @Test
  void refusesUnknownPerson() {
    assertThatThrownBy(() -> useCase.changeEmail(MISSING_PERSON_ID, "nouvelle@example.test"))
        .isInstanceOf(PersonNotFoundException.class);
    assertThat(repository.savedEmails()).isEmpty();
  }

  @Test
  void refusesAnonymizedPersonWithoutSaving() {
    Person anonymized = existingPerson().anonymize();
    repository.add(anonymized);

    assertThatThrownBy(() -> useCase.changeEmail(anonymized.id(), "nouvelle@example.test"))
        .isInstanceOf(PersonAnonymizedException.class);
    assertThat(repository.savedEmails()).isEmpty();
  }

  @Test
  void propagatesValidationErrorsWithoutSaving() {
    Person original = existingPerson();

    assertThatThrownBy(() -> useCase.changeEmail(original.id(), "pas-un-email"))
        .isInstanceOf(PersonValidationException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(repository.findById(original.id()).orElseThrow().email())
        .isEqualTo("marie.dupont@example.test");
  }
}
