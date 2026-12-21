package fr.unify.identity.infrastructure.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class HmacPersonPseudonymizerTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

  @Test
  void computesStableKeyedHmacSha256Pseudonym() {
    HmacPersonPseudonymizer pseudonymizer = new HmacPersonPseudonymizer("test-key");

    assertThat(pseudonymizer.pseudonymize(PERSON_ID))
        .isEqualTo("15b683fb496a5d2b5f34824686c1e656446d716a2029b66a707e9ffefad52a37");
    assertThat(pseudonymizer.pseudonymize(PERSON_ID))
        .isEqualTo(pseudonymizer.pseudonymize(PERSON_ID));
  }

  @Test
  void producesDifferentPseudonymsForDifferentPersonsOrKeys() {
    HmacPersonPseudonymizer pseudonymizer = new HmacPersonPseudonymizer("test-key");

    assertThat(pseudonymizer.pseudonymize(UUID.randomUUID()))
        .isNotEqualTo(pseudonymizer.pseudonymize(PERSON_ID));
    assertThat(new HmacPersonPseudonymizer("autre-cle").pseudonymize(PERSON_ID))
        .isNotEqualTo(pseudonymizer.pseudonymize(PERSON_ID));
  }

  @Test
  void rejectsMissingKey() {
    assertThatThrownBy(() -> new HmacPersonPseudonymizer(null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new HmacPersonPseudonymizer("  "))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
