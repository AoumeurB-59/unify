package fr.unify.identity.domain;

import java.util.Locale;
import java.util.Optional;

/** Langue des e-mails techniques du changement d'e-mail (français, arabe RTL ou anglais). */
public enum EmailChangeLanguage {
  FR("fr"),
  AR("ar"),
  EN("en");

  private final String code;

  EmailChangeLanguage(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }

  public static Optional<EmailChangeLanguage> fromCode(String raw) {
    if (raw == null) {
      return Optional.empty();
    }
    String normalized = raw.trim().toLowerCase(Locale.ROOT);
    for (EmailChangeLanguage language : values()) {
      if (language.code.equals(normalized)) {
        return Optional.of(language);
      }
    }
    return Optional.empty();
  }
}
