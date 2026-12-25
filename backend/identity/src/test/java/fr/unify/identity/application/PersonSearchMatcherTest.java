package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PersonSearchMatcherTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000123");
  private static final PersonSummary PERSON =
      new PersonSummary(
          PERSON_ID, "Éléonore", "Amina", LocalDate.of(1990, 1, 1), "amina.eleonore@example.test");

  @Test
  void matchesFirstNameLastNameFullNameAndUuid() {
    assertThat(PersonSearchMatcher.matches(PERSON, "Amina")).isTrue();
    assertThat(PersonSearchMatcher.matches(PERSON, "amin")).isTrue();
    assertThat(PersonSearchMatcher.matches(PERSON, "Éléonore")).isTrue();
    assertThat(PersonSearchMatcher.matches(PERSON, "Amina Éléonore")).isTrue();
    assertThat(PersonSearchMatcher.matches(PERSON, "Éléonore Amina")).isTrue();
    assertThat(PersonSearchMatcher.matches(PERSON, PERSON_ID.toString())).isTrue();
    assertThat(PersonSearchMatcher.matches(PERSON, PERSON_ID.toString().toUpperCase())).isTrue();
    assertThat(PersonSearchMatcher.matches(PERSON, PERSON_ID.toString().replace("-", ""))).isTrue();
  }

  @Test
  void ignoresCaseAccentsAndExtraSpaces() {
    assertThat(PersonSearchMatcher.matches(PERSON, "  eleonore   amin  ")).isTrue();
    assertThat(PersonSearchMatcher.matches(PERSON, "AMINA")).isTrue();
  }

  @Test
  void rejectsBlankUnknownOrPartialUuid() {
    assertThat(PersonSearchMatcher.matches(PERSON, "   ")).isFalse();
    assertThat(PersonSearchMatcher.matches(PERSON, "Dupont")).isFalse();
    assertThat(PersonSearchMatcher.matches(PERSON, "123")).isFalse();
  }
}
