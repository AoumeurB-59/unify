package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class ProfileCodeGeneratorTest {

  @Test
  void derivesAnUppercaseAsciiCodeFromTheFrenchName() {
    assertThat(ProfileCodeGenerator.generate("Accueil périscolaire", code -> false))
        .isEqualTo("ACCUEIL_PERISCOLAIRE");
    assertThat(ProfileCodeGenerator.generate("  Élève référent  ", code -> false))
        .isEqualTo("ELEVE_REFERENT");
    assertThat(ProfileCodeGenerator.generate("Cœur d'atelier 2026", code -> false))
        .isEqualTo("COEUR_D_ATELIER_2026");
  }

  @Test
  void fallsBackWhenTheNameHasNoAsciiCharacter() {
    assertThat(ProfileCodeGenerator.generate("مسؤول", code -> false)).isEqualTo("PROFIL");
  }

  @Test
  void suffixesOnCollisionOrReservedBuiltInCode() {
    assertThat(ProfileCodeGenerator.generate("Accueil", Set.of("ACCUEIL", "ACCUEIL_2")::contains))
        .isEqualTo("ACCUEIL_3");
    assertThat(ProfileCodeGenerator.generate("Administrateur", code -> false))
        .isEqualTo("ADMINISTRATEUR_2");
  }

  @Test
  void limitsTheCodeToFiftyCharactersAndKeepsTheSuffix() {
    String name = "Service " + "x".repeat(120);
    String first = ProfileCodeGenerator.generate(name, code -> false);
    String second = ProfileCodeGenerator.generate(name, Set.of(first)::contains);

    assertThat(first).hasSize(50).matches("[A-Z0-9_]+");
    assertThat(second).hasSizeLessThanOrEqualTo(50).matches("[A-Z0-9_]+").endsWith("_2");
    assertThat(second).isNotEqualTo(first);
  }
}
