package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.Profile;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DemoAccountSeedTest {

  private static final PersonDraft PERSON =
      new PersonDraft("Demo", "Amina", LocalDate.of(1980, 1, 15), "admin.demo@example.test", null);

  @Test
  void keepsPersonAndImmutableProfiles() {
    Set<Profile> profiles = new HashSet<>(Set.of(Profile.ADMINISTRATEUR));

    DemoAccountSeed seed = new DemoAccountSeed(PERSON, profiles);
    profiles.add(Profile.INTERVENANT);

    assertThat(seed.person()).isEqualTo(PERSON);
    assertThat(seed.profiles()).containsExactly(Profile.ADMINISTRATEUR);
  }

  @Test
  void rejectsMissingPerson() {
    assertThatThrownBy(() -> new DemoAccountSeed(null, Set.of(Profile.INTERVENANT)))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejectsMissingOrEmptyProfiles() {
    assertThatThrownBy(() -> new DemoAccountSeed(PERSON, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DemoAccountSeed(PERSON, Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsNullProfileEntry() {
    assertThatThrownBy(() ->
            new DemoAccountSeed(PERSON, new HashSet<>(Arrays.asList(Profile.INTERVENANT, null))))
        .isInstanceOf(NullPointerException.class);
  }
}
