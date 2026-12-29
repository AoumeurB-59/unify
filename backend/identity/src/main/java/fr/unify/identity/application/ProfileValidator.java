package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.ProfileColor;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Valide et normalise les champs mutables d'un Profil (ADR 0043). */
final class ProfileValidator {

  static final int NAME_MAX_LENGTH = 80;
  static final int DESCRIPTION_MAX_LENGTH = 500;

  private ProfileValidator() {}

  record Fields(
      String nameFr,
      String nameAr,
      String nameEn,
      String descriptionFr,
      String descriptionAr,
      String descriptionEn,
      ProfileColor color,
      boolean mfaRequired) {}

  static Fields validate(
      ProfileInput input,
      ProfileRepository profiles,
      String excludedCode,
      ProfileColor defaultColor,
      boolean defaultMfaRequired) {
    Objects.requireNonNull(input, "input");
    Objects.requireNonNull(profiles, "profiles");
    Objects.requireNonNull(defaultColor, "defaultColor");
    List<ProfileFieldError> errors = new ArrayList<>();
    List<Profile> existing = profiles.findAll();
    String nameFr = validateName(input.nameFr(), ProfileFieldError.NAME_FR, errors);
    String nameAr = validateName(input.nameAr(), ProfileFieldError.NAME_AR, errors);
    String nameEn = validateName(input.nameEn(), ProfileFieldError.NAME_EN, errors);
    String descriptionFr =
        validateDescription(input.descriptionFr(), ProfileFieldError.DESCRIPTION_FR, errors);
    String descriptionAr =
        validateDescription(input.descriptionAr(), ProfileFieldError.DESCRIPTION_AR, errors);
    String descriptionEn =
        validateDescription(input.descriptionEn(), ProfileFieldError.DESCRIPTION_EN, errors);
    ProfileColor color = validateColor(input.color(), defaultColor, errors);
    checkUniqueness(
        existing, excludedCode, ProfileFieldError.NAME_FR, nameFr, Profile::nameFr, errors);
    checkUniqueness(
        existing, excludedCode, ProfileFieldError.NAME_AR, nameAr, Profile::nameAr, errors);
    checkUniqueness(
        existing, excludedCode, ProfileFieldError.NAME_EN, nameEn, Profile::nameEn, errors);
    if (!errors.isEmpty()) {
      throw new ProfileValidationException(errors);
    }
    boolean mfaRequired = input.mfaRequired() == null ? defaultMfaRequired : input.mfaRequired();
    return new Fields(
        nameFr, nameAr, nameEn, descriptionFr, descriptionAr, descriptionEn, color, mfaRequired);
  }

  private static String validateName(String raw, String field, List<ProfileFieldError> errors) {
    String trimmed = raw == null ? "" : raw.trim();
    if (trimmed.isEmpty()) {
      errors.add(new ProfileFieldError(field, ProfileFieldError.REQUIRED));
      return trimmed;
    }
    if (trimmed.length() > NAME_MAX_LENGTH) {
      errors.add(new ProfileFieldError(field, ProfileFieldError.TOO_LONG));
    }
    return trimmed;
  }

  private static String validateDescription(
      String raw, String field, List<ProfileFieldError> errors) {
    if (raw == null) {
      return null;
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (trimmed.length() > DESCRIPTION_MAX_LENGTH) {
      errors.add(new ProfileFieldError(field, ProfileFieldError.TOO_LONG));
    }
    return trimmed;
  }

  private static ProfileColor validateColor(
      String raw, ProfileColor defaultColor, List<ProfileFieldError> errors) {
    if (raw == null) {
      return defaultColor;
    }
    try {
      return ProfileColor.fromValue(raw.trim());
    } catch (IllegalArgumentException exception) {
      errors.add(new ProfileFieldError(ProfileFieldError.COLOR, ProfileFieldError.INVALID_COLOR));
      return defaultColor;
    }
  }

  private static void checkUniqueness(
      List<Profile> existing,
      String excludedCode,
      String field,
      String candidate,
      java.util.function.Function<Profile, String> existingName,
      List<ProfileFieldError> errors) {
    if (candidate.isEmpty()) {
      return;
    }
    boolean alreadyInvalid = errors.stream().anyMatch(error -> error.field().equals(field));
    if (alreadyInvalid) {
      return;
    }
    String normalized = candidate.toLowerCase(Locale.ROOT);
    boolean duplicate =
        existing.stream()
            .filter(profile -> excludedCode == null || !profile.code().equals(excludedCode))
            .map(existingName)
            .filter(Objects::nonNull)
            .anyMatch(name -> name.trim().toLowerCase(Locale.ROOT).equals(normalized));
    if (duplicate) {
      errors.add(new ProfileFieldError(field, ProfileFieldError.NAME_ALREADY_EXISTS));
    }
  }
}
