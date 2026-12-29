package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class MfaPolicyTest {

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00Z");

  private static Profile profile(String code, boolean mfaRequired) {
    return new Profile(
        code,
        "Nom",
        "اسم",
        "Name",
        null,
        null,
        null,
        ProfileColor.NEUTRAL,
        mfaRequired,
        CREATED_AT);
  }

  @Test
  void requiresMfaAccordingToProfileMetadata() {
    assertThat(MfaPolicy.requiresMfa(List.of(profile(Profile.ADMINISTRATEUR, true)))).isTrue();
    assertThat(MfaPolicy.requiresMfa(List.of(profile(Profile.INTERVENANT, false)))).isFalse();
  }

  @Test
  void requiresMfaWhenAtLeastOneCumulativeProfileRequiresIt() {
    List<Profile> profiles =
        List.of(profile(Profile.INTERVENANT, false), profile(Profile.ADMINISTRATEUR, true));

    assertThat(MfaPolicy.requiresMfa(profiles)).isTrue();
  }

  @Test
  void doesNotRequireMfaWithoutProfileOrWithOnlyOptionalProfiles() {
    assertThat(MfaPolicy.requiresMfa(List.of())).isFalse();
    assertThat(
            MfaPolicy.requiresMfa(
                List.of(
                    profile(Profile.INTERVENANT, false),
                    profile(Profile.ELEVE_ADHERENT, false),
                    profile(Profile.PARENT_RESPONSABLE_LEGAL, false))))
        .isFalse();
  }
}
