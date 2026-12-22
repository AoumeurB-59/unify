package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.DemoAccountSeed;
import fr.unify.identity.domain.Profile;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DemoAccountsTest {

  @Test
  void coversAllFiveProfilesWithFictitiousContactsOnly() {
    List<DemoAccountSeed> accounts = DemoAccounts.fakeAccounts();

    assertThat(accounts).hasSize(5);
    assertThat(accounts)
        .extracting(DemoAccountSeed::profiles)
        .containsExactlyInAnyOrder(
            Set.of(Profile.ADMINISTRATEUR),
            Set.of(Profile.PERSONNEL_ADMINISTRATIF),
            Set.of(Profile.INTERVENANT),
            Set.of(Profile.ELEVE_ADHERENT),
            Set.of(Profile.PARENT_RESPONSABLE_LEGAL));
    assertThat(accounts.stream().flatMap(seed -> seed.profiles().stream()).toList())
        .containsAll(List.of(Profile.values()));
    assertThat(accounts).extracting(seed -> seed.person().email()).doesNotHaveDuplicates();
    assertThat(accounts)
        .allSatisfy(seed -> {
          assertThat(seed.person().email())
              .endsWith("@example.test")
              .isEqualTo(seed.person().email().toLowerCase());
          assertThat(seed.person().lastName()).isNotBlank();
          assertThat(seed.person().firstName()).isNotBlank();
          assertThat(seed.person().birthDate()).isBefore(LocalDate.now());
          assertThat(seed.person().phone()).startsWith("+33 6 00 00 00 0");
        });
  }

  @Test
  void returnsAnUnmodifiableList() {
    List<DemoAccountSeed> accounts = DemoAccounts.fakeAccounts();

    assertThatThrownBy(() -> accounts.add(DemoAccounts.fakeAccounts().getFirst()))
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
