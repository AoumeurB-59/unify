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
  void rejectsInvalidPhone() {
    assertValidation(
        () ->
            Person.create(
                "Dupont",
                "Marie",
                BIRTH_DATE,
                "marie.dupont@example.test",
                "+213 6 552233446699888998888"),
        tuple("phone", PersonFieldError.INVALID_PHONE));
    assertValidation(
        () -> Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "1234567"),
        tuple("phone", PersonFieldError.INVALID_PHONE));
    assertValidation(
        () ->
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "1234567890123456"),
        tuple("phone", PersonFieldError.INVALID_PHONE));
    assertValidation(
        () ->
            Person.create(
                "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678abc"),
        tuple("phone", PersonFieldError.INVALID_PHONE));

    Person formatted =
        Person.create(
            "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "+33 (0)6 12 34 56 78");
    assertThat(formatted.phone()).isEqualTo("+33 (0)6 12 34 56 78");
    Person national =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");
    assertThat(national.phone()).isEqualTo("0612345678");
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
            "0612345678",
            false);

    assertThat(person.id())
        .isEqualTo(java.util.UUID.fromString("00000000-0000-0000-0000-000000000001"));
    assertThat(person.lastName()).isEqualTo("Dupont");
    assertThat(person.firstName()).isEqualTo("Marie");
    assertThat(person.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(person.email()).isEqualTo("marie.dupont@example.test");
    assertThat(person.phone()).isEqualTo("0612345678");
    assertThat(person.anonymized()).isFalse();
  }

  @Test
  void reconstitutesAnonymizationMarker() {
    Person person =
        Person.reconstitute(
            java.util.UUID.fromString("00000000-0000-0000-0000-000000000001"),
            Person.ANONYMIZED_NAME,
            Person.ANONYMIZED_NAME,
            Person.ANONYMIZED_BIRTH_DATE,
            "anonyme-1@anonyme.invalid",
            null,
            true);

    assertThat(person.anonymized()).isTrue();
  }

  @Test
  void updatesOnlyEditableFieldsAndPreservesIdentityAndEmail() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    PersonUpdate update = person.update("  Martin  ", "  Claire ", BIRTH_DATE, " 0711223344 ");

    assertThat(update.changedFields()).containsExactly("lastName", "firstName", "phone");
    Person updated = update.person();
    assertThat(updated.id()).isEqualTo(person.id());
    assertThat(updated.lastName()).isEqualTo("Martin");
    assertThat(updated.firstName()).isEqualTo("Claire");
    assertThat(updated.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(updated.email()).isEqualTo("marie.dupont@example.test");
    assertThat(updated.phone()).isEqualTo("0711223344");
    assertThat(updated.anonymized()).isFalse();
    assertThat(person.lastName()).isEqualTo("Dupont");
  }

  @Test
  void reportsOnlyChangedFieldsInStableOrder() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    assertThat(person.update(" Dupont ", "Claire", BIRTH_DATE, "0612345678").changedFields())
        .containsExactly("firstName");
    assertThat(person.update("Martin", "Marie", BIRTH_DATE, null).changedFields())
        .containsExactly("lastName", "phone");
  }

  @Test
  void treatsUnchangedUpdateAsNoOpWithoutChangingValues() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    PersonUpdate update = person.update("  Dupont ", "Marie", BIRTH_DATE, "  0612345678  ");

    assertThat(update.changedFields()).isEmpty();
    assertThat(update.person()).isSameAs(person);
  }

  @Test
  void clearsPhoneWithNullOrBlankOrEmptyValue() {
    Person withPhone =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    PersonUpdate clearedWithNull = withPhone.update("Dupont", "Marie", BIRTH_DATE, null);
    PersonUpdate clearedWithBlank = withPhone.update("Dupont", "Marie", BIRTH_DATE, "   ");
    PersonUpdate clearedWithEmpty = withPhone.update("Dupont", "Marie", BIRTH_DATE, "");

    assertThat(clearedWithNull.changedFields()).containsExactly("phone");
    assertThat(clearedWithNull.person().phone()).isNull();
    assertThat(clearedWithBlank.changedFields()).containsExactly("phone");
    assertThat(clearedWithBlank.person().phone()).isNull();
    assertThat(clearedWithEmpty.changedFields()).containsExactly("phone");
    assertThat(clearedWithEmpty.person().phone()).isNull();

    Person withoutPhone =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", null);
    assertThat(withoutPhone.update("Dupont", "Marie", BIRTH_DATE, "   ").changedFields()).isEmpty();
  }

  @Test
  void rejectsInvalidUpdateFields() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    assertValidation(
        () -> person.update(null, "   ", BIRTH_DATE, "0".repeat(Person.MAX_PHONE_LENGTH + 1)),
        tuple("lastName", PersonFieldError.REQUIRED),
        tuple("firstName", PersonFieldError.REQUIRED),
        tuple("phone", PersonFieldError.TOO_LONG));

    assertValidation(
        () -> person.update("Dupont", "Marie", BIRTH_DATE, "+213 6 552233446699888998888"),
        tuple("phone", PersonFieldError.INVALID_PHONE));

    assertValidation(
        () ->
            person.update(
                "a".repeat(Person.MAX_NAME_LENGTH + 1),
                "a".repeat(Person.MAX_NAME_LENGTH + 1),
                BIRTH_DATE,
                null),
        tuple("lastName", PersonFieldError.TOO_LONG),
        tuple("firstName", PersonFieldError.TOO_LONG));
  }

  @Test
  void updatesBirthDateAndReportsItAmongChangedFields() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    PersonUpdate update = person.update("Dupont", "Marie", LocalDate.of(1991, 6, 15), "0612345678");

    assertThat(update.changedFields()).containsExactly("birthDate");
    Person updated = update.person();
    assertThat(updated.id()).isEqualTo(person.id());
    assertThat(updated.birthDate()).isEqualTo(LocalDate.of(1991, 6, 15));
    assertThat(updated.email()).isEqualTo("marie.dupont@example.test");
    assertThat(updated.phone()).isEqualTo("0612345678");
  }

  @Test
  void rejectsMissingOrFutureBirthDateOnUpdate() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    assertValidation(
        () -> person.update("Dupont", "Marie", null, null),
        tuple("birthDate", PersonFieldError.REQUIRED));

    assertValidation(
        () -> person.update("Dupont", "Marie", LocalDate.now().plusDays(1), null),
        tuple("birthDate", PersonFieldError.INVALID_BIRTH_DATE));
  }

  @Test
  void reportsBirthDateInStableOrderAmongOtherChangedFields() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    PersonUpdate update =
        person.update("Martin", "Claire", LocalDate.of(1991, 6, 15), "0711223344");

    assertThat(update.changedFields())
        .containsExactly("lastName", "firstName", "birthDate", "phone");
  }

  @Test
  void refusesToUpdateAnAnonymizedPerson() {
    Person anonymized =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678")
            .anonymize();

    assertThatThrownBy(() -> anonymized.update("Dupont", "Marie", BIRTH_DATE, null))
        .isInstanceOf(PersonAnonymizedException.class)
        .hasMessageContaining(anonymized.id().toString())
        .satisfies(exception ->
            assertThat(((PersonAnonymizedException) exception).personId())
                .isEqualTo(anonymized.id()));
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
    assertThat(anonymized.anonymized()).isTrue();
    assertThat(person.anonymized()).isFalse();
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

  @Test
  void changesEmailWithNormalizationAndReportsEmailAsOnlyChangedField() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    PersonUpdate update = person.changeEmail("  Nouvelle.Adresse@Example.TEST ");

    assertThat(update.changedFields()).containsExactly("email");
    Person updated = update.person();
    assertThat(updated.id()).isEqualTo(person.id());
    assertThat(updated.email()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(updated.lastName()).isEqualTo("Dupont");
    assertThat(updated.firstName()).isEqualTo("Marie");
    assertThat(updated.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(updated.phone()).isEqualTo("0612345678");
    assertThat(updated.anonymized()).isFalse();
    assertThat(person.email()).isEqualTo("marie.dupont@example.test");
  }

  @Test
  void treatsUnchangedEmailAsNoOp() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    PersonUpdate update = person.changeEmail("  MARIE.DUPONT@Example.TEST ");

    assertThat(update.changedFields()).isEmpty();
    assertThat(update.person()).isSameAs(person);
  }

  @Test
  void rejectsInvalidEmailOnChange() {
    Person person =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678");

    assertValidation(() -> person.changeEmail(" "), tuple("email", PersonFieldError.REQUIRED));
    assertValidation(
        () -> person.changeEmail("pas-un-email"), tuple("email", PersonFieldError.INVALID_EMAIL));
    assertValidation(
        () -> person.changeEmail("a".repeat(Person.MAX_EMAIL_LENGTH) + "@example.test"),
        tuple("email", PersonFieldError.TOO_LONG));
  }

  @Test
  void refusesToChangeEmailOfAnonymizedPerson() {
    Person anonymized =
        Person.create("Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", "0612345678")
            .anonymize();

    assertThatThrownBy(() -> anonymized.changeEmail("nouvelle@example.test"))
        .isInstanceOf(PersonAnonymizedException.class);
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
