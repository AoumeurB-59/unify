package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailChangeTokenTest {

  @Test
  void hashesTokenAsLowercaseSha256HexDigest() {
    assertThat(EmailChangeToken.hash("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    assertThat(EmailChangeToken.hash(""))
        .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
  }

  @Test
  void producesStableDistinctDigestsForDifferentTokens() {
    String first = EmailChangeToken.hash("jeton-1");
    String second = EmailChangeToken.hash("jeton-2");

    assertThat(first).hasSize(64).matches("[0-9a-f]{64}");
    assertThat(first).isEqualTo(EmailChangeToken.hash("jeton-1"));
    assertThat(first).isNotEqualTo(second);
  }
}
