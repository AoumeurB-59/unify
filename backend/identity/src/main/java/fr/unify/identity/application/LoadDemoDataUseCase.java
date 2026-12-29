package fr.unify.identity.application;

import fr.unify.identity.domain.AuditActors;
import java.util.Collection;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Charge un jeu de données de démonstration fictif (Personnes, Comptes utilisateur et Profils)
 * uniquement depuis les profils de développement et de test (ADR 0032). Le chargement est
 * idempotent et rejouable : chaque entrée déjà rattachée à un Compte utilisateur est ignorée sans
 * nouvel appel au fournisseur d'identité, et une reprise réutilise la Personne ou l'utilisateur
 * Keycloak existants (retrouvés par e-mail) avant de créer le Compte manquant.
 */
public class LoadDemoDataUseCase {

  private final UserAccountRepository accounts;
  private final PersonProvisioningPort persons;
  private final AccountInvitationProvisioner provisioner;

  public LoadDemoDataUseCase(
      UserAccountRepository accounts,
      ProfileRepository profiles,
      PersonProvisioningPort persons,
      IdentityProviderPort identityProvider,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.persons = Objects.requireNonNull(persons, "persons");
    this.provisioner =
        new AccountInvitationProvisioner(
            accounts, Objects.requireNonNull(profiles, "profiles"), identityProvider, auditLog);
  }

  @Transactional
  public DemoDataLoadResult load(Collection<DemoAccountSeed> seeds) {
    Objects.requireNonNull(seeds, "seeds");
    int created = 0;
    int existing = 0;
    for (DemoAccountSeed seed : seeds) {
      Objects.requireNonNull(seed, "seed");
      PersonSummary person = persons.findOrCreate(seed.person());
      if (accounts.findByPersonId(person.id()).isPresent()) {
        existing++;
        continue;
      }
      provisioner.provisionAndInvite(person, seed.profiles(), AuditActors.SYSTEM);
      created++;
    }
    return new DemoDataLoadResult(created, existing);
  }
}
