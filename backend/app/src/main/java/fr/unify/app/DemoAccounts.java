package fr.unify.app;

import fr.unify.identity.application.DemoAccountSeed;
import fr.unify.identity.application.PersonDraft;
import fr.unify.identity.domain.Profile;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Jeu de données fictif de démonstration (dev/test uniquement, ADR 0032) couvrant les cinq Profils.
 * Toutes les identités et coordonnées sont inventées et utilisent le domaine réservé {@code
 * example.test} : aucune donnée personnelle réelle n'est présente dans le dépôt.
 */
final class DemoAccounts {

  private static final List<DemoAccountSeed> ACCOUNTS =
      List.of(
          seed(
              "Amina",
              LocalDate.of(1980, 1, 15),
              "admin.demo@example.test",
              "+33 6 00 00 00 01",
              Profile.ADMINISTRATEUR),
          seed(
              "Benoit",
              LocalDate.of(1985, 2, 20),
              "personnel.demo@example.test",
              "+33 6 00 00 00 02",
              Profile.PERSONNEL_ADMINISTRATIF),
          seed(
              "Chloe",
              LocalDate.of(1990, 3, 25),
              "intervenant.demo@example.test",
              "+33 6 00 00 00 03",
              Profile.INTERVENANT),
          seed(
              "Dounia",
              LocalDate.of(2005, 4, 10),
              "eleve.demo@example.test",
              "+33 6 00 00 00 04",
              Profile.ELEVE_ADHERENT),
          seed(
              "Emile",
              LocalDate.of(1975, 5, 5),
              "parent.demo@example.test",
              "+33 6 00 00 00 05",
              Profile.PARENT_RESPONSABLE_LEGAL));

  private DemoAccounts() {}

  static List<DemoAccountSeed> fakeAccounts() {
    return ACCOUNTS;
  }

  private static DemoAccountSeed seed(
      String firstName, LocalDate birthDate, String email, String phone, Profile profile) {
    return new DemoAccountSeed(
        new PersonDraft("Demo", firstName, birthDate, email, phone), Set.of(profile));
  }
}
