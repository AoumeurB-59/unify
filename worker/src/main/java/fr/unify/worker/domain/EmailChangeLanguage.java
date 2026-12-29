package fr.unify.worker.domain;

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

  public static EmailChangeLanguage fromCode(String code) {
    if ("fr".equals(code)) {
      return FR;
    }
    if ("ar".equals(code)) {
      return AR;
    }
    if ("en".equals(code)) {
      return EN;
    }
    throw new IllegalStateException("Langue d'e-mail inconnue : " + code);
  }
}
