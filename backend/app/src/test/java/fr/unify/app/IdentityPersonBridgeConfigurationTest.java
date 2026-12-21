package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.unify.identity.application.PersonDraft;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonValidationException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityPersonBridgeConfigurationTest {

  private static final LocalDate BIRTH_DATE = LocalDate.of(1980, 1, 1);

  private final PersonRepository persons = mock(PersonRepository.class);
  private final IdentityPersonBridgeConfiguration configuration =
      new IdentityPersonBridgeConfiguration();
  private final PersonProvisioningPort provisioning = configuration.personProvisioningPort(persons);

  @Test
  void reusesExistingPersonFoundByNormalizedEmail() {
    Person existing =
        Person.reconstitute(
            UUID.fromString("00000000-0000-0000-0000-000000000102"),
            "AdminExistant",
            "Premier",
            BIRTH_DATE,
            "admin.premier@example.test",
            null);
    when(persons.findByEmail("admin.premier@example.test")).thenReturn(Optional.of(existing));

    var summary =
        provisioning.findOrCreate(
            new PersonDraft(
                " autre nom ", " autre prenom ", BIRTH_DATE, " ADMIN.PREMIER@example.test ", null));

    assertThat(summary.id()).isEqualTo(existing.id());
    assertThat(summary.lastName()).isEqualTo("AdminExistant");
    assertThat(summary.email()).isEqualTo("admin.premier@example.test");
    verify(persons, never()).save(any());
  }

  @Test
  void createsAndSavesPersonWhenEmailIsUnknown() {
    when(persons.findByEmail("admin.premier@example.test")).thenReturn(Optional.empty());
    when(persons.save(any(Person.class))).thenAnswer(invocation -> invocation.getArgument(0));

    var summary =
        provisioning.findOrCreate(
            new PersonDraft(
                " Admin ", " Premier ", BIRTH_DATE, "admin.premier@example.test", " 0612345678 "));

    assertThat(summary.lastName()).isEqualTo("Admin");
    assertThat(summary.firstName()).isEqualTo("Premier");
    assertThat(summary.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(summary.email()).isEqualTo("admin.premier@example.test");
    verify(persons).save(any(Person.class));
  }

  @Test
  void propagatesPersonValidationErrors() {
    assertThatThrownBy(() ->
            provisioning.findOrCreate(
                new PersonDraft("", "Premier", BIRTH_DATE, "pas-un-email", null)))
        .isInstanceOf(PersonValidationException.class);
    verify(persons, never()).findByEmail(any());
    verify(persons, never()).save(any());
  }
}
