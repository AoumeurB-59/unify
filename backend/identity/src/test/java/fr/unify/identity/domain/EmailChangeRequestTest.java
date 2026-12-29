package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EmailChangeRequestTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000601");
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

  @Test
  void createsNormalizedRequestWithDefaultFrenchLanguageAnd24HoursValidity() {
    EmailChangeRequest request =
        EmailChangeRequest.create(
            PERSON_ID,
            "  Nouvelle.Adresse@Example.TEST ",
            null,
            " subject-marie ",
            EmailChangeChannel.SELF_SERVICE,
            NOW);

    assertThat(request.id()).isNotNull();
    assertThat(request.personId()).isEqualTo(PERSON_ID);
    assertThat(request.newEmail()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(request.language()).isEqualTo(EmailChangeLanguage.FR);
    assertThat(request.requestedBy()).isEqualTo("subject-marie");
    assertThat(request.channel()).isEqualTo(EmailChangeChannel.SELF_SERVICE);
    assertThat(request.tokenHash()).isNull();
    assertThat(request.createdAt()).isEqualTo(NOW);
    assertThat(request.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
    assertThat(request.isExpiredAt(NOW)).isFalse();
    assertThat(request.isExpiredAt(request.expiresAt())).isTrue();
  }

  @Test
  void acceptsArabicLanguage() {
    EmailChangeRequest request =
        EmailChangeRequest.create(
            PERSON_ID,
            "nouvelle.adresse@example.test",
            " ar ",
            "subject-marie",
            EmailChangeChannel.ADMINISTRATION,
            NOW);

    assertThat(request.language()).isEqualTo(EmailChangeLanguage.AR);
    assertThat(request.channel()).isEqualTo(EmailChangeChannel.ADMINISTRATION);
  }

  @Test
  void acceptsEnglishLanguage() {
    EmailChangeRequest request =
        EmailChangeRequest.create(
            PERSON_ID,
            "nouvelle.adresse@example.test",
            " EN ",
            "subject-marie",
            EmailChangeChannel.SELF_SERVICE,
            NOW);

    assertThat(request.language()).isEqualTo(EmailChangeLanguage.EN);
    assertThat(EmailChangeLanguage.fromCode("en")).contains(EmailChangeLanguage.EN);
    assertThat(EmailChangeLanguage.fromCode("EN")).contains(EmailChangeLanguage.EN);
  }

  @Test
  void rejectsMissingTooLongInvalidEmailAndInvalidLanguageWithStableCodes() {
    assertInvalid(
        () ->
            EmailChangeRequest.create(
                PERSON_ID, "  ", null, "subject", EmailChangeChannel.SELF_SERVICE, NOW),
        new EmailChangeRequestFieldError("email", "REQUIRED"));

    assertInvalid(
        () ->
            EmailChangeRequest.create(
                PERSON_ID, "a".repeat(321), null, "subject", EmailChangeChannel.SELF_SERVICE, NOW),
        new EmailChangeRequestFieldError("email", "TOO_LONG"));

    assertInvalid(
        () ->
            EmailChangeRequest.create(
                PERSON_ID, "pas-un-email", null, "subject", EmailChangeChannel.SELF_SERVICE, NOW),
        new EmailChangeRequestFieldError("email", "INVALID_EMAIL"));

    assertInvalid(
        () ->
            EmailChangeRequest.create(
                PERSON_ID,
                "valide@example.test",
                "de",
                "subject",
                EmailChangeChannel.SELF_SERVICE,
                NOW),
        new EmailChangeRequestFieldError("language", "INVALID_LANGUAGE"));
  }

  @Test
  void collectsAllValidationErrors() {
    assertInvalid(
        () ->
            EmailChangeRequest.create(
                PERSON_ID, "", "", "subject", EmailChangeChannel.SELF_SERVICE, NOW),
        new EmailChangeRequestFieldError("email", "REQUIRED"),
        new EmailChangeRequestFieldError("language", "INVALID_LANGUAGE"));
  }

  @Test
  void validatesAndNormalizesTargetWithoutCreatingARequest() {
    EmailChangeTarget target =
        EmailChangeRequest.validateTarget("  Nouvelle.Adresse@Example.TEST ", " ar ");

    assertThat(target.email()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(target.language()).isEqualTo(EmailChangeLanguage.AR);

    assertThatThrownBy(() -> EmailChangeRequest.validateTarget("", "de"))
        .isInstanceOfSatisfying(
            EmailChangeRequestValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new EmailChangeRequestFieldError("email", "REQUIRED"),
                        new EmailChangeRequestFieldError("language", "INVALID_LANGUAGE")));
  }

  @Test
  void rejectsBlankRequester() {
    assertThatThrownBy(() ->
            EmailChangeRequest.create(
                PERSON_ID,
                "valide@example.test",
                "fr",
                "   ",
                EmailChangeChannel.SELF_SERVICE,
                NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void reconstituteKeepsPersistedValuesAndTokenHash() {
    EmailChangeRequest request =
        EmailChangeRequest.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            "valide@example.test",
            EmailChangeLanguage.AR,
            "subject",
            EmailChangeChannel.ADMINISTRATION,
            "a".repeat(64),
            NOW,
            NOW.plus(Duration.ofHours(24)));

    assertThat(request.tokenHash()).isEqualTo("a".repeat(64));
    assertThat(request.language()).isEqualTo(EmailChangeLanguage.AR);
    assertThat(EmailChangeLanguage.fromCode("AR")).contains(EmailChangeLanguage.AR);
    assertThat(EmailChangeLanguage.fromCode("de")).isEmpty();
  }

  private static void assertInvalid(
      Runnable creation, EmailChangeRequestFieldError... expectedErrors) {
    assertThatThrownBy(creation::run)
        .isInstanceOf(EmailChangeRequestValidationException.class)
        .satisfies(exception -> {
          EmailChangeRequestValidationException invalid =
              (EmailChangeRequestValidationException) exception;
          assertThat(invalid.errors()).containsExactly(expectedErrors);
        });
  }
}
