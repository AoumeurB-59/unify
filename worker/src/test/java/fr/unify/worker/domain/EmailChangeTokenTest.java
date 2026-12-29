package fr.unify.worker.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EmailChangeTokenTest {

  @Test
  void generatesStrongUrlSafeTokensOf256Bits() {
    Set<String> tokens = new HashSet<>();
    for (int index = 0; index < 100; index++) {
      String token = EmailChangeToken.generate();
      assertThat(token).matches("^[A-Za-z0-9_-]{43}$");
      assertThat(java.util.Base64.getUrlDecoder().decode(token)).hasSize(32);
      tokens.add(token);
    }
    assertThat(tokens).hasSize(100);
  }

  @Test
  void hashesTokenAsLowercaseHexSha256() {
    assertThat(EmailChangeToken.hash("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    String token = EmailChangeToken.generate();
    assertThat(EmailChangeToken.hash(token)).matches("^[0-9a-f]{64}$");
    assertThat(EmailChangeToken.hash(token)).isEqualTo(EmailChangeToken.hash(token));
    assertThatThrownBy(() -> EmailChangeToken.hash(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void mapsLanguageCodesAndRejectsUnknown() {
    assertThat(EmailChangeLanguage.fromCode("fr")).isEqualTo(EmailChangeLanguage.FR);
    assertThat(EmailChangeLanguage.fromCode("ar")).isEqualTo(EmailChangeLanguage.AR);
    assertThat(EmailChangeLanguage.fromCode("en")).isEqualTo(EmailChangeLanguage.EN);
    assertThat(EmailChangeLanguage.FR.code()).isEqualTo("fr");
    assertThat(EmailChangeLanguage.AR.code()).isEqualTo("ar");
    assertThat(EmailChangeLanguage.EN.code()).isEqualTo("en");
    assertThatThrownBy(() -> EmailChangeLanguage.fromCode("de"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void requestExpiresAtInclusive() {
    java.time.Instant expires = java.time.Instant.parse("2026-12-27T10:00:00Z");
    EmailChangeRequest request =
        new EmailChangeRequest(
            java.util.UUID.randomUUID(),
            java.util.UUID.randomUUID(),
            "nouvelle@example.test",
            EmailChangeLanguage.FR,
            expires,
            null);
    assertThat(request.isExpiredAt(expires.minusSeconds(1))).isFalse();
    assertThat(request.isExpiredAt(expires)).isTrue();
    assertThat(request.isExpiredAt(expires.plusSeconds(1))).isTrue();
  }
}
