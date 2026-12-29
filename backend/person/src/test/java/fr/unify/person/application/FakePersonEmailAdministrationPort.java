package fr.unify.person.application;

import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonValidationException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

final class FakePersonEmailAdministrationPort implements PersonEmailAdministrationPort {

  private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
  private static final Instant DEFAULT_EXPIRY = Instant.parse("2026-12-27T10:00:00Z");

  private final Set<UUID> linkedAccounts = new HashSet<>();
  private final Set<String> takenOutside = new HashSet<>();
  private final List<DeferredRequest> deferredRequests = new ArrayList<>();
  private final List<CancelCall> cancels = new ArrayList<>();
  private Optional<PendingEmailChangeView> deferredResult =
      Optional.of(new PendingEmailChangeView("nouvelle@example.test", DEFAULT_EXPIRY));
  private boolean failProvider;

  void linkAccount(UUID personId) {
    linkedAccounts.add(personId);
  }

  void takenOutside(String email) {
    takenOutside.add(email);
  }

  void deferredResult(Optional<PendingEmailChangeView> result) {
    deferredResult = result;
  }

  void failProvider(boolean fail) {
    failProvider = fail;
  }

  List<DeferredRequest> deferredRequests() {
    return List.copyOf(deferredRequests);
  }

  List<CancelCall> cancels() {
    return List.copyOf(cancels);
  }

  @Override
  public ValidatedEmailChange validateEmailChange(String email, String language) {
    if (failProvider) {
      throw new PersonIdentityProviderUnavailableException();
    }
    List<PersonFieldError> errors = new ArrayList<>();
    String normalized = normalizeEmail(email, errors);
    String normalizedLanguage = normalizeLanguage(language, errors);
    if (!errors.isEmpty()) {
      throw new PersonValidationException(errors);
    }
    return new ValidatedEmailChange(normalized, normalizedLanguage);
  }

  @Override
  public boolean hasLinkedAccount(UUID personId) {
    return linkedAccounts.contains(personId);
  }

  @Override
  public Optional<PendingEmailChangeView> requestDeferredEmailChange(
      UUID personId, ValidatedEmailChange validated, String actor) {
    if (failProvider) {
      throw new PersonIdentityProviderUnavailableException();
    }
    deferredRequests.add(
        new DeferredRequest(personId, validated.email(), validated.language(), actor));
    return deferredResult;
  }

  @Override
  public void cancelPendingEmailChange(UUID personId, String actor) {
    cancels.add(new CancelCall(personId, actor));
  }

  @Override
  public boolean isEmailTakenOutside(UUID personId, String email) {
    if (failProvider) {
      throw new PersonIdentityProviderUnavailableException();
    }
    return takenOutside.contains(email);
  }

  private static String normalizeEmail(String raw, List<PersonFieldError> errors) {
    if (raw == null || raw.isBlank()) {
      errors.add(new PersonFieldError("email", PersonFieldError.REQUIRED));
      return null;
    }
    String normalized = raw.trim().toLowerCase(Locale.ROOT);
    if (normalized.length() > 320) {
      errors.add(new PersonFieldError("email", PersonFieldError.TOO_LONG));
    } else if (!EMAIL_PATTERN.matcher(normalized).matches()) {
      errors.add(new PersonFieldError("email", PersonFieldError.INVALID_EMAIL));
    }
    return normalized;
  }

  private static String normalizeLanguage(String raw, List<PersonFieldError> errors) {
    if (raw == null) {
      return "fr";
    }
    String normalized = raw.trim().toLowerCase(Locale.ROOT);
    if (!normalized.equals("fr") && !normalized.equals("ar") && !normalized.equals("en")) {
      errors.add(new PersonFieldError("language", "INVALID_LANGUAGE"));
      return null;
    }
    return normalized;
  }

  record DeferredRequest(UUID personId, String email, String language, String actor) {}

  record CancelCall(UUID personId, String actor) {}
}
