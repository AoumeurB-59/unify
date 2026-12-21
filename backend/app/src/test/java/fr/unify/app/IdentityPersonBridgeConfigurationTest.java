package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fr.unify.identity.application.InvalidPersonDraftException;
import fr.unify.identity.application.PersonDraft;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.person.application.FindOrCreatePersonUseCase;
import fr.unify.person.application.NewPerson;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonValidationException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityPersonBridgeConfigurationTest {

  private static final LocalDate BIRTH_DATE = LocalDate.of(1980, 1, 1);

  private final FindOrCreatePersonUseCase findOrCreatePerson =
      mock(FindOrCreatePersonUseCase.class);
  private final IdentityPersonBridgeConfiguration configuration =
      new IdentityPersonBridgeConfiguration();
  private final PersonProvisioningPort provisioning =
      configuration.personProvisioningPort(findOrCreatePerson);

  @Test
  void mapsPersonDraftToNewPersonAndReturnsSummary() {
    Person person =
        Person.reconstitute(
            UUID.fromString("00000000-0000-0000-0000-000000000102"),
            "Admin",
            "Premier",
            BIRTH_DATE,
            "admin.premier@example.test",
            null);
    when(findOrCreatePerson.findOrCreate(
            new NewPerson(
                "Admin", "Premier", BIRTH_DATE, "admin.premier@example.test", "+33 6 00 00 00 00")))
        .thenReturn(person);

    var summary =
        provisioning.findOrCreate(
            new PersonDraft(
                "Admin", "Premier", BIRTH_DATE, "admin.premier@example.test", "+33 6 00 00 00 00"));

    assertThat(summary.id()).isEqualTo(person.id());
    assertThat(summary.lastName()).isEqualTo("Admin");
    assertThat(summary.firstName()).isEqualTo("Premier");
    assertThat(summary.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(summary.email()).isEqualTo("admin.premier@example.test");
  }

  @Test
  void translatesPersonValidationErrorsToIdentityOwnedException() {
    when(findOrCreatePerson.findOrCreate(
            new NewPerson("", "Premier", BIRTH_DATE, "pas-un-email", null)))
        .thenThrow(
            new PersonValidationException(
                List.of(
                    new PersonFieldError("lastName", "REQUIRED"),
                    new PersonFieldError("email", "INVALID_EMAIL"))));

    assertThatThrownBy(() ->
            provisioning.findOrCreate(
                new PersonDraft("", "Premier", BIRTH_DATE, "pas-un-email", null)))
        .isInstanceOf(InvalidPersonDraftException.class)
        .satisfies(exception -> {
          InvalidPersonDraftException invalid = (InvalidPersonDraftException) exception;
          assertThat(invalid.violations())
              .containsExactly(
                  new InvalidPersonDraftException.Violation("lastName", "REQUIRED"),
                  new InvalidPersonDraftException.Violation("email", "INVALID_EMAIL"));
        });
  }
}
