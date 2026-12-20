package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MfaPolicyTest {

  @Test
  void requiresMfaForAdministrateur() {
    assertThat(MfaPolicy.requiresMfa(Set.of(Profile.ADMINISTRATEUR))).isTrue();
  }

  @Test
  void requiresMfaForPersonnelAdministratif() {
    assertThat(MfaPolicy.requiresMfa(Set.of(Profile.PERSONNEL_ADMINISTRATIF))).isTrue();
  }

  @Test
  void doesNotRequireMfaForSelfServiceProfiles() {
    assertThat(MfaPolicy.requiresMfa(Set.of(Profile.INTERVENANT))).isFalse();
    assertThat(MfaPolicy.requiresMfa(Set.of(Profile.ELEVE_ADHERENT))).isFalse();
    assertThat(MfaPolicy.requiresMfa(Set.of(Profile.PARENT_RESPONSABLE_LEGAL))).isFalse();
  }

  @Test
  void requiresMfaWhenAtLeastOneCumulativeProfileRequiresIt() {
    Set<Profile> profiles = EnumSet.of(Profile.INTERVENANT, Profile.ADMINISTRATEUR);

    assertThat(MfaPolicy.requiresMfa(profiles)).isTrue();
  }

  @Test
  void doesNotRequireMfaWithoutProfile() {
    assertThat(MfaPolicy.requiresMfa(Set.of())).isFalse();
  }
}
