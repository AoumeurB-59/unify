package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.ProfileColor;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ProfileValidatorTest {

  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();

  @Test
  void normalizesFieldsAndAppliesDefaults() {
    ProfileValidator.Fields defaults =
        ProfileValidator.validate(
            new ProfileInput(
                "  Trésorier  ",
                "  أمين الصندوق  ",
                "  Treasurer  ",
                "  Gère la trésorerie  ",
                "   ",
                null,
                null,
                null),
            profiles,
            null,
            ProfileColor.PRIMARY,
            false);

    assertThat(defaults.nameFr()).isEqualTo("Trésorier");
    assertThat(defaults.nameAr()).isEqualTo("أمين الصندوق");
    assertThat(defaults.nameEn()).isEqualTo("Treasurer");
    assertThat(defaults.descriptionFr()).isEqualTo("Gère la trésorerie");
    assertThat(defaults.descriptionAr()).isNull();
    assertThat(defaults.descriptionEn()).isNull();
    assertThat(defaults.color()).isEqualTo(ProfileColor.PRIMARY);
    assertThat(defaults.mfaRequired()).isFalse();

    ProfileValidator.Fields explicit =
        ProfileValidator.validate(
            new ProfileInput(
                "Secrétaire",
                "أمين",
                "Secretary",
                "Description FR",
                "وصف",
                "English description",
                " info ",
                true),
            profiles,
            null,
            ProfileColor.NEUTRAL,
            false);

    assertThat(explicit.descriptionFr()).isEqualTo("Description FR");
    assertThat(explicit.descriptionAr()).isEqualTo("وصف");
    assertThat(explicit.descriptionEn()).isEqualTo("English description");
    assertThat(explicit.color()).isEqualTo(ProfileColor.INFO);
    assertThat(explicit.mfaRequired()).isTrue();
  }

  @Test
  void reportsEveryFieldViolationWithStableCodes() {
    ProfileInput input =
        new ProfileInput(
            "   ", null, "x".repeat(81), "   ", "y".repeat(501), null, "chartreuse", true);

    assertThatThrownBy(
            () -> ProfileValidator.validate(input, profiles, null, ProfileColor.DANGER, true))
        .isInstanceOf(ProfileValidationException.class)
        .satisfies(exception ->
            assertThat(((ProfileValidationException) exception).errors())
                .containsExactly(
                    new ProfileFieldError(ProfileFieldError.NAME_FR, ProfileFieldError.REQUIRED),
                    new ProfileFieldError(ProfileFieldError.NAME_AR, ProfileFieldError.REQUIRED),
                    new ProfileFieldError(ProfileFieldError.NAME_EN, ProfileFieldError.TOO_LONG),
                    new ProfileFieldError(
                        ProfileFieldError.DESCRIPTION_AR, ProfileFieldError.TOO_LONG),
                    new ProfileFieldError(
                        ProfileFieldError.COLOR, ProfileFieldError.INVALID_COLOR)));
  }

  @Test
  void rejectsDuplicateNamesPerLanguageIgnoringCaseAndWhitespace() {
    ProfileInput input =
        new ProfileInput(
            "  administrateur ", " متدخل ", "administrative STAFF", null, null, null, null, null);

    assertThatThrownBy(
            () -> ProfileValidator.validate(input, profiles, null, ProfileColor.NEUTRAL, true))
        .isInstanceOf(ProfileValidationException.class)
        .satisfies(exception ->
            assertThat(((ProfileValidationException) exception).errors())
                .containsExactly(
                    new ProfileFieldError(
                        ProfileFieldError.NAME_FR, ProfileFieldError.NAME_ALREADY_EXISTS),
                    new ProfileFieldError(
                        ProfileFieldError.NAME_AR, ProfileFieldError.NAME_ALREADY_EXISTS),
                    new ProfileFieldError(
                        ProfileFieldError.NAME_EN, ProfileFieldError.NAME_ALREADY_EXISTS)));
  }

  @Test
  void skipsDuplicateCheckWhenTheFieldIsAlreadyInvalid() {
    String overlongName = "N".repeat(81);
    profiles.add(
        new Profile(
            "PROFIL_LONG",
            overlongName,
            "اسم طويل",
            "Long profile",
            null,
            null,
            null,
            ProfileColor.NEUTRAL,
            false,
            Instant.EPOCH));

    ProfileInput input =
        new ProfileInput(
            overlongName, "اسم فريد", "Unique english name", null, null, null, null, null);

    assertThatThrownBy(
            () -> ProfileValidator.validate(input, profiles, null, ProfileColor.NEUTRAL, true))
        .isInstanceOf(ProfileValidationException.class)
        .satisfies(exception ->
            assertThat(((ProfileValidationException) exception).errors())
                .containsExactly(
                    new ProfileFieldError(ProfileFieldError.NAME_FR, ProfileFieldError.TOO_LONG)));
  }

  @Test
  void excludesTheUpdatedProfileFromUniquenessChecks() {
    ProfileValidator.Fields updated =
        ProfileValidator.validate(
            new ProfileInput(
                "Administrateur", "مسؤول", "Administrator", null, null, null, "primary", true),
            profiles,
            Profile.ADMINISTRATEUR,
            ProfileColor.NEUTRAL,
            true);

    assertThat(updated.nameFr()).isEqualTo("Administrateur");
    assertThat(updated.color()).isEqualTo(ProfileColor.PRIMARY);

    assertThatThrownBy(() ->
            ProfileValidator.validate(
                new ProfileInput(
                    "Intervenant", "مسؤول", "Administrator", null, null, null, null, null),
                profiles,
                Profile.ADMINISTRATEUR,
                ProfileColor.NEUTRAL,
                true))
        .isInstanceOf(ProfileValidationException.class)
        .satisfies(exception ->
            assertThat(((ProfileValidationException) exception).errors())
                .containsExactly(
                    new ProfileFieldError(
                        ProfileFieldError.NAME_FR, ProfileFieldError.NAME_ALREADY_EXISTS)));
  }

  @Test
  void validatesFieldErrorArguments() {
    assertThatThrownBy(() -> new ProfileFieldError(null, "REQUIRED"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ProfileFieldError("  ", "REQUIRED"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ProfileFieldError("nameFr", null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ProfileFieldError("nameFr", " "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new ProfileFieldError("nameFr", "REQUIRED").field()).isEqualTo("nameFr");
    assertThat(new ProfileFieldError("nameFr", "REQUIRED").code()).isEqualTo("REQUIRED");
  }
}
