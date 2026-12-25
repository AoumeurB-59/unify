package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;
import java.util.Objects;

/**
 * Écriture du journal d'audit enrichie du nom de son acteur et de la Personne cible pour
 * l'affichage. Le prénom et le nom valent {@code null} lorsque l'acteur n'est pas rattaché à un
 * Compte utilisateur existant (commande système, requête anonyme, Keycloak ou Compte supprimé) ou
 * lorsque la Personne cible n'est pas renseignée ou ne peut pas être résolue.
 */
public record AuditEntryView(
    AuditEntry entry,
    String actorFirstName,
    String actorLastName,
    String personFirstName,
    String personLastName) {

  public AuditEntryView {
    Objects.requireNonNull(entry, "entry");
  }
}
