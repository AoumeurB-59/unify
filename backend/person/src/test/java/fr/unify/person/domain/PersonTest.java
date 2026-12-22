package fr.unify.person.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class PersonTest {

  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);

  @Test
  void createsPersonWithTrimmedNamesAndOptionalPhone() {
    Person person =
        Person.create(
            "  Dupont ",
            " Marie ",
            BIRTH_DATE,
            "  Marie.Dupont@Example.TEST ",
            " +33 6 12 34 56 78 ");

    assertThat(person.id()).isNotNull();
    assertThat(person.lastName()).isEqualTo("Dupont");
    assertThat(person.firstName()).isEqualTo("Marie");
    assertThat(person.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(person.email()).isEqualTo("marie.dupont@example.test");
    assertThat(person.phone()).isEqualTo("+33 6 12 34 56 78");
  }

  @Test
  void treatsBlankPhoneAsAbsent() {
    Person withBlankPhone =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "   ");
    Person withNullPhone =
        Person.create("Martin", "Paul", BIRTH_DATE, "paul.martin@example.test", null);

    assertThat(withBlankPhone.phone()).isNull();
    assertThat(withNullPhone.phone()).isNull();
  }

  @Test
  void rejectsMissingRequiredFields() {
    assertValidation(
        () -> Person.create(null, "   ", null, " ", null),
        tuple("lastName", PersonFieldError.REQUIRED),
        tuple("firstName", PersonFieldError.REQUIRED),
        tuple("birthDate", PersonFieldError.REQUIRED),
        tuple("email", PersonFieldError.REQUIRED));
  }

  @Test
  void rejectsInvalidEmail() {
    assertValidation(
        () -> Person.create("Dupont", "Marie", BIRTH_DATE, "pas-un-email", null),
        tuple("email", PersonFieldError.INVALID_EMAIL));

    assertValidation(
        () -> Person.create("Dupont", "Marie", BIRTH_DATE, "marie@example", null),
        tuple("email", PersonFieldError.INVALID_EMAIL));
  }

  @Test
  void rejectsFutureBirthDate() {
    assertValidation(
        () ->
            Person.create(
                "Dupont", "Marie", LocalDate.now().plusDays(1), "marie@example.test", null),
        tuple("birthDate", PersonFieldError.INVALID_BIRTH_DATE));
  }

  @Test
  void rejectsTooLongFields() {
    String tooLongName = "a".repeat(Person.MAX_NAME_LENGTH + 1);
    String tooLongEmail = "a".repeat(Person.MAX_EMAIL_LENGTH) + "@example.test";
    String tooLongPhone = "0".repeat(Person.MAX_PHONE_LENGTH + 1);

    assertValidation(
        () -> Person.create(tooLongName, tooLongName, BIRTH_DATE, tooLongEmail, tooLongPhone),
        tuple("lastName", PersonFieldError.TOO_LONG),
        tuple("firstName", PersonFieldError.TOO_LONG),
        tuple("email", PersonFieldError.TOO_LONG),
        tuple("phone", PersonFieldError.TOO_LONG));
  }

  @Test
  void reconstitutesPersistedPerson() {
    Person person =
        Person.reconstitute(
            java.util.UUID.fromString("00000000-0000-0000-0000-000000000001"),
            "Dupont",
            "Marie",
            BIRTH_DATE,
            "marie.dupont@example.test",
            "0612345678");

    assertThat(person.id())
        .isEqualTo(java.util.UUID.fromString("00000000-0000-0000-0000-000000000001"));
    assertThat(person.lastName()).isEqualTo("Dupont");
    assertThat(person.firstName()).isEqualTo("Marie");
    assertThat(person.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(person.email()).isEqualTo("marie.dupont@example.test");
    assertThat(person.phone()).isEqualTo("0612345678");
  }

  @Test
  void anonymizesIdentityAndContactDataWithoutKeepingOriginalValues() {
    Person person =
        Person.create(
            "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "+33 6 12 34 56 78");

    Person anonymized = person.anonymize();

    assertThat(anonymized.id()).isEqualTo(person.id());
    assertThat(anonymized.lastName()).isNotBlank().isNotEqualTo("Dupont");
    assertThat(anonymized.firstName()).isNotBlank().isNotEqualTo("Marie");
    assertThat(anonymized.birthDate()).isNotEqualTo(BIRTH_DATE);
    assertThat(anonymized.email())
        .isNotEqualTo("marie.dupont@example.test")
        .matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        .isEqualTo(anonymized.email().toLowerCase(Locale.ROOT));
    assertThat(anonymized.phone()).isNull();
  }

  @Test
  void producesDistinctAnonymousEmailsForEachAnonymization() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    Person first = person.anonymize();
    Person second = person.anonymize();

    assertThat(first.email()).isNotEqualTo(second.email());
    assertThat(person.email()).isEqualTo("marie.dupont@example.test");
    assertThat(person.lastName()).isEqualTo("Dupont");
  }

  private static void assertValidation(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
      org.assertj.core.groups.Tuple... expectedErrors) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            PersonValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .extracting(PersonFieldError::field, PersonFieldError::code)
                    .containsExactly(expectedErrors));
  }
}
