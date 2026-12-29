package fr.unify.identity.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Demande de changement d'e-mail en attente de vérification (état interne, ADR 0040). Tant que la
 * demande n'est pas confirmée, ni l'adresse de la Personne ni l'identité de connexion Keycloak ne
 * changent. Au plus une demande existe par Personne ; une nouvelle demande remplace la précédente.
 * L'adresse cible est normalisée et validée comme à la création d'une Personne ; seule l'empreinte
 * SHA-256 du jeton (généré par le worker) est conservée, jamais le jeton lui-même.
 */
public final class EmailChangeRequest {

  public static final Duration VALIDITY = Duration.ofHours(24);
  public static final int MAX_EMAIL_LENGTH = 320;

  private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

  private final UUID id;
  private final UUID personId;
  private final String newEmail;
  private final EmailChangeLanguage language;
  private final String requestedBy;
  private final EmailChangeChannel channel;
  private final String tokenHash;
  private final Instant createdAt;
  private final Instant expiresAt;

  private EmailChangeRequest(
      UUID id,
      UUID personId,
      String newEmail,
      EmailChangeLanguage language,
      String requestedBy,
      EmailChangeChannel channel,
      String tokenHash,
      Instant createdAt,
      Instant expiresAt) {
    this.id = Objects.requireNonNull(id, "id");
    this.personId = Objects.requireNonNull(personId, "personId");
    this.newEmail = Objects.requireNonNull(newEmail, "newEmail");
    this.language = Objects.requireNonNull(language, "language");
    this.requestedBy = Objects.requireNonNull(requestedBy, "requestedBy");
    this.channel = Objects.requireNonNull(channel, "channel");
    this.tokenHash = tokenHash;
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
  }

  /**
   * Crée une nouvelle demande après validation de l'adresse cible (normalisée : espaces retirés,
   * minuscules) et de la langue (`fr` par défaut, `ar` ou `en` ; toute autre valeur est refusée).
   * La langue absente (`null`) vaut `fr`. L'expiration est fixée à création + 24 h.
   */
  public static EmailChangeRequest create(
      UUID personId,
      String rawEmail,
      String rawLanguage,
      String requestedBy,
      EmailChangeChannel channel,
      Instant now) {
    Objects.requireNonNull(personId, "personId");
    Objects.requireNonNull(requestedBy, "requestedBy");
    Objects.requireNonNull(channel, "channel");
    Objects.requireNonNull(now, "now");
    EmailChangeTarget target = validateTarget(rawEmail, rawLanguage);
    String actor = requestedBy.trim();
    if (actor.isEmpty()) {
      throw new IllegalArgumentException("Le sujet demandeur d'une demande ne peut pas être vide");
    }
    return new EmailChangeRequest(
        UUID.randomUUID(),
        personId,
        target.email(),
        target.language(),
        actor,
        channel,
        null,
        now,
        now.plus(VALIDITY));
  }

  /**
   * Valide et normalise l'adresse cible (espaces retirés, minuscules, format et longueur) ainsi que
   * la langue (`fr` par défaut, `ar` ou `en`), sans créer de demande.
   */
  public static EmailChangeTarget validateTarget(String rawEmail, String rawLanguage) {
    List<EmailChangeRequestFieldError> errors = new ArrayList<>();
    String email = normalizeEmail(rawEmail, errors);
    EmailChangeLanguage language = parseLanguage(rawLanguage, errors);
    if (!errors.isEmpty()) {
      throw new EmailChangeRequestValidationException(errors);
    }
    return new EmailChangeTarget(email, language);
  }

  /** Reconstitue une demande lue depuis la persistance (données déjà validées). */
  public static EmailChangeRequest reconstitute(
      UUID id,
      UUID personId,
      String newEmail,
      EmailChangeLanguage language,
      String requestedBy,
      EmailChangeChannel channel,
      String tokenHash,
      Instant createdAt,
      Instant expiresAt) {
    return new EmailChangeRequest(
        id, personId, newEmail, language, requestedBy, channel, tokenHash, createdAt, expiresAt);
  }

  public UUID id() {
    return id;
  }

  public UUID personId() {
    return personId;
  }

  public String newEmail() {
    return newEmail;
  }

  public EmailChangeLanguage language() {
    return language;
  }

  public String requestedBy() {
    return requestedBy;
  }

  public EmailChangeChannel channel() {
    return channel;
  }

  public String tokenHash() {
    return tokenHash;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant expiresAt() {
    return expiresAt;
  }

  /** Indique si la demande est expirée à l'instant donné (expiration incluse). */
  public boolean isExpiredAt(Instant instant) {
    Objects.requireNonNull(instant, "instant");
    return !expiresAt.isAfter(instant);
  }

  private static String normalizeEmail(String raw, List<EmailChangeRequestFieldError> errors) {
    if (raw == null || raw.isBlank()) {
      errors.add(new EmailChangeRequestFieldError("email", EmailChangeRequestFieldError.REQUIRED));
      return null;
    }
    String normalized = raw.trim().toLowerCase(Locale.ROOT);
    if (normalized.length() > MAX_EMAIL_LENGTH) {
      errors.add(new EmailChangeRequestFieldError("email", EmailChangeRequestFieldError.TOO_LONG));
      return normalized;
    }
    if (!EMAIL_PATTERN.matcher(normalized).matches()) {
      errors.add(
          new EmailChangeRequestFieldError("email", EmailChangeRequestFieldError.INVALID_EMAIL));
    }
    return normalized;
  }

  private static EmailChangeLanguage parseLanguage(
      String raw, List<EmailChangeRequestFieldError> errors) {
    if (raw == null) {
      return EmailChangeLanguage.FR;
    }
    return EmailChangeLanguage.fromCode(raw)
        .orElseGet(() -> {
          errors.add(
              new EmailChangeRequestFieldError(
                  "language", EmailChangeRequestFieldError.INVALID_LANGUAGE));
          return null;
        });
  }
}
