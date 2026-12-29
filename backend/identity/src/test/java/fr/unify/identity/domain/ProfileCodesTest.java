package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ProfileCodesTest {

  @Test
  void normalizesCodesAddsSelfServiceAndSortsCanonicallyThenCustomAlphabetically() {
    Set<String> normalized =
        ProfileCodes.normalize(
            List.of("ZEBRE", "INTERVENANT", " ADMINISTRATEUR ", "ELEVE_ADHERENT", "ACCUEIL"));

    assertThat(normalized)
        .containsExactly(
            Profile.ADMINISTRATEUR,
            Profile.INTERVENANT,
            Profile.ELEVE_ADHERENT,
            "ACCUEIL",
            "ZEBRE");
  }

  @Test
  void alwaysAddsSelfServiceWhenAbsentAndRejectsBlankOrNullCode() {
    assertThat(ProfileCodes.normalize(List.of())).containsExactly(Profile.ELEVE_ADHERENT);
    assertThatThrownBy(() -> ProfileCodes.normalize(java.util.Arrays.asList("OK", null)))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> ProfileCodes.normalize(List.of("  ")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void profileMetadataExposesBuiltInAndImmutableFlags() {
    Instant createdAt = Instant.parse("2026-01-01T00:00:00Z");
    Profile admin =
        new Profile(
            Profile.ADMINISTRATEUR,
            "Administrateur",
            "مسؤول",
            "Administrator",
            null,
            null,
            null,
            ProfileColor.PRIMARY,
            true,
            createdAt);
    Profile custom =
        new Profile(
            "ACCUEIL",
            "Accueil",
            "الاستقبال",
            "Welcome desk",
            null,
            null,
            null,
            ProfileColor.NEUTRAL,
            false,
            createdAt);

    assertThat(admin.builtIn()).isTrue();
    assertThat(admin.immutable()).isTrue();
    assertThat(custom.builtIn()).isFalse();
    assertThat(custom.immutable()).isFalse();
    assertThat(ProfileColor.fromValue("warning")).isEqualTo(ProfileColor.WARNING);
    assertThat(ProfileColor.PRIMARY.value()).isEqualTo("primary");
    assertThatThrownBy(() -> ProfileColor.fromValue("rose"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
