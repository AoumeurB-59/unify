package fr.unify.person.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Personne : identité civile et coordonnées (ADR 0001, ADR 0022). Ne porte aucune qualité
 * (Adhérent, Élève, Intervenant, Responsable légal) et existe indépendamment d'un Compte
 * utilisateur.
 */
public final class Person {

  public static final int MAX_NAME_LENGTH = 200;
  public static final int MAX_EMAIL_LENGTH = 320;
  public static final int MAX_PHONE_LENGTH = 40;
  public static final int MIN_PHONE_DIGITS = 8;
  public static final int MAX_PHONE_DIGITS = 15;

  /** Valeur de remplacement des champs d'identité d'une Personne anonymisée. */
  public static final String ANONYMIZED_NAME = "Anonymisé";

  /** Date de naissance de remplacement d'une Personne anonymisée (aucune donnée réelle). */
  public static final LocalDate ANONYMIZED_BIRTH_DATE = LocalDate.of(1900, 1, 1);

  private static final String ANONYMIZED_EMAIL_DOMAIN = "anonyme.invalid";

  private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

  /**
   * Téléphone facultatif au format international ou national : indicatif {@code +} optionnel en
   * tête, chiffres, espaces, points, tirets et parenthèses, commençant et finissant par un chiffre.
   */
  private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+?[0-9](?:[0-9 .()-]*[0-9])?$");

  private final UUID id;
  private final String lastName;
  private final String firstName;
  private final LocalDate birthDate;
  private final String email;
  private final String phone;
  private final boolean anonymized;

  private Person(
      UUID id,
      String lastName,
      String firstName,
      LocalDate birthDate,
      String email,
      String phone,
      boolean anonymized) {
    this.id = Objects.requireNonNull(id, "id");
    this.lastName = Objects.requireNonNull(lastName, "lastName");
    this.firstName = Objects.requireNonNull(firstName, "firstName");
    this.birthDate = Objects.requireNonNull(birthDate, "birthDate");
    this.email = Objects.requireNonNull(email, "email");
    this.phone = phone;
    this.anonymized = anonymized;
  }

  /** Crée une Personne après validation des champs et normalisation de l'e-mail. */
  public static Person create(
      String lastName, String firstName, LocalDate birthDate, String email, String phone) {
    List<PersonFieldError> errors = new ArrayList<>();
    String normalizedLastName = requiredText(lastName, "lastName", MAX_NAME_LENGTH, errors);
    String normalizedFirstName = requiredText(firstName, "firstName", MAX_NAME_LENGTH, errors);
    validateBirthDate(birthDate, errors);
    String normalizedEmail = normalizeEmail(email, errors);
    String normalizedPhone = normalizePhone(phone, errors);
    if (!errors.isEmpty()) {
      throw new PersonValidationException(errors);
    }
    return new Person(
        UUID.randomUUID(),
        normalizedLastName,
        normalizedFirstName,
        birthDate,
        normalizedEmail,
        normalizedPhone,
        false);
  }

  /** Reconstitue une Personne lue depuis la persistance (données déjà validées). */
  public static Person reconstitute(
      UUID id,
      String lastName,
      String firstName,
      LocalDate birthDate,
      String email,
      String phone,
      boolean anonymized) {
    return new Person(id, lastName, firstName, birthDate, email, phone, anonymized);
  }

  public UUID id() {
    return id;
  }

  public String lastName() {
    return lastName;
  }

  public String firstName() {
    return firstName;
  }

  public LocalDate birthDate() {
    return birthDate;
  }

  public String email() {
    return email;
  }

  public String phone() {
    return phone;
  }

  /** Indique si cette Personne a été irréversiblement anonymisée (ADR 0027). */
  public boolean anonymized() {
    return anonymized;
  }

  /**
   * Modifie les seuls champs éditables (nom, prénom, date de naissance, téléphone) en validant et
   * normalisant les valeurs comme à la création, sans jamais toucher à l'identifiant ni à l'e-mail.
   * Une Personne anonymisée ne peut plus être modifiée.
   */
  public PersonUpdate update(String lastName, String firstName, LocalDate birthDate, String phone) {
    if (anonymized) {
      throw new PersonAnonymizedException(id);
    }
    List<PersonFieldError> errors = new ArrayList<>();
    String normalizedLastName = requiredText(lastName, "lastName", MAX_NAME_LENGTH, errors);
    String normalizedFirstName = requiredText(firstName, "firstName", MAX_NAME_LENGTH, errors);
    validateBirthDate(birthDate, errors);
    String normalizedPhone = normalizePhone(phone, errors);
    if (!errors.isEmpty()) {
      throw new PersonValidationException(errors);
    }
    List<String> changedFields = new ArrayList<>();
    if (!Objects.equals(this.lastName, normalizedLastName)) {
      changedFields.add("lastName");
    }
    if (!Objects.equals(this.firstName, normalizedFirstName)) {
      changedFields.add("firstName");
    }
    if (!Objects.equals(this.birthDate, birthDate)) {
      changedFields.add("birthDate");
    }
    if (!Objects.equals(this.phone, normalizedPhone)) {
      changedFields.add("phone");
    }
    if (changedFields.isEmpty()) {
      return new PersonUpdate(this, changedFields);
    }
    Person updated =
        new Person(
            id, normalizedLastName, normalizedFirstName, birthDate, email, normalizedPhone, false);
    return new PersonUpdate(updated, changedFields);
  }

  /**
   * Modifie la seule adresse e-mail en la validant et la normalisant comme à la création, sans
   * toucher aux autres attributs de la Personne. Une Personne anonymisée ne peut plus être modifiée
   * ; une adresse identique après normalisation est un no-op.
   */
  public PersonUpdate changeEmail(String email) {
    if (anonymized) {
      throw new PersonAnonymizedException(id);
    }
    List<PersonFieldError> errors = new ArrayList<>();
    String normalizedEmail = normalizeEmail(email, errors);
    if (!errors.isEmpty()) {
      throw new PersonValidationException(errors);
    }
    if (Objects.equals(this.email, normalizedEmail)) {
      return new PersonUpdate(this, List.of());
    }
    Person updated = new Person(id, lastName, firstName, birthDate, normalizedEmail, phone, false);
    return new PersonUpdate(updated, List.of("email"));
  }

  /**
   * Retourne une copie irréversiblement anonymisée de cette Personne (ADR 0027, ticket 11) :
   * l'identité civile et les coordonnées sont remplacées par des valeurs neutres non
   * réidentifiables, sans conserver aucune valeur d'origine. L'identifiant stable est conservé afin
   * que les rattachements et le journal d'audit (identifiant pseudonymisé) restent lisibles. Un
   * e-mail unique et aléatoire est généré pour respecter l'unicité des Personnes.
   */
  public Person anonymize() {
    return new Person(
        id,
        ANONYMIZED_NAME,
        ANONYMIZED_NAME,
        ANONYMIZED_BIRTH_DATE,
        "anonyme-" + UUID.randomUUID() + "@" + ANONYMIZED_EMAIL_DOMAIN,
        null,
        true);
  }

  private static String requiredText(
      String raw, String field, int maxLength, List<PersonFieldError> errors) {
    if (raw == null || raw.isBlank()) {
      errors.add(new PersonFieldError(field, PersonFieldError.REQUIRED));
      return null;
    }
    String trimmed = raw.trim();
    if (trimmed.length() > maxLength) {
      errors.add(new PersonFieldError(field, PersonFieldError.TOO_LONG));
    }
    return trimmed;
  }

  private static void validateBirthDate(LocalDate birthDate, List<PersonFieldError> errors) {
    if (birthDate == null) {
      errors.add(new PersonFieldError("birthDate", PersonFieldError.REQUIRED));
    } else if (birthDate.isAfter(LocalDate.now())) {
      errors.add(new PersonFieldError("birthDate", PersonFieldError.INVALID_BIRTH_DATE));
    }
  }

  private static String normalizeEmail(String raw, List<PersonFieldError> errors) {
    if (raw == null || raw.isBlank()) {
      errors.add(new PersonFieldError("email", PersonFieldError.REQUIRED));
      return null;
    }
    String normalized = raw.trim().toLowerCase(Locale.ROOT);
    if (normalized.length() > MAX_EMAIL_LENGTH) {
      errors.add(new PersonFieldError("email", PersonFieldError.TOO_LONG));
      return normalized;
    }
    if (!EMAIL_PATTERN.matcher(normalized).matches()) {
      errors.add(new PersonFieldError("email", PersonFieldError.INVALID_EMAIL));
    }
    return normalized;
  }

  private static String normalizePhone(String raw, List<PersonFieldError> errors) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String trimmed = raw.trim();
    if (trimmed.length() > MAX_PHONE_LENGTH) {
      errors.add(new PersonFieldError("phone", PersonFieldError.TOO_LONG));
      return trimmed;
    }
    long digits = trimmed.chars().filter(character -> character >= '0' && character <= '9').count();
    if (!PHONE_PATTERN.matcher(trimmed).matches()
        || digits < MIN_PHONE_DIGITS
        || digits > MAX_PHONE_DIGITS) {
      errors.add(new PersonFieldError("phone", PersonFieldError.INVALID_PHONE));
    }
    return trimmed;
  }
}
