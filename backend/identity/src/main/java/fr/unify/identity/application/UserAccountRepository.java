package fr.unify.identity.application;

import fr.unify.identity.domain.UserAccount;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Port sortant de persistance des Comptes utilisateur. */
public interface UserAccountRepository {

  UserAccount save(UserAccount account);

  /** Supprime définitivement le Compte utilisateur et ses Profils. */
  void delete(UserAccount account);

  Optional<UserAccount> findBySubject(String subject);

  Optional<UserAccount> findByPersonId(UUID personId);

  /**
   * Retourne les Comptes utilisateur rattachés aux Personnes demandées. L'implémentation par défaut
   * interroge chaque Personne ; les adaptateurs de persistance peuvent la remplacer par une requête
   * groupée.
   */
  default List<UserAccount> findByPersonIds(Collection<UUID> personIds) {
    return personIds.stream().map(this::findByPersonId).flatMap(Optional::stream).toList();
  }

  /**
   * Passe atomiquement l'invitation d'un Compte utilisateur de {@code PENDING} à {@code ACCEPTED}
   * et retourne {@code true} si la transition a eu lieu (idempotent et sûr en concurrence).
   */
  boolean markInvitationAccepted(UUID accountId);

  boolean existsByPersonId(UUID personId);

  /**
   * Retourne un Compte utilisateur portant le code de Profil demandé, s'il en existe au moins un.
   */
  Optional<UserAccount> findAnyByProfile(String profileCode);

  /**
   * Retourne tous les Comptes utilisateur portant le code de Profil demandé. Les adaptateurs de
   * persistance doivent retourner tous les porteurs.
   */
  default List<UserAccount> findAllByProfile(String profileCode) {
    throw new UnsupportedOperationException(
        "findAllByProfile doit être implémenté par l'adaptateur");
  }

  /**
   * Compte les Comptes utilisateur porteurs de chaque code de Profil présent dans les attributions.
   */
  Map<String, Long> countAccountsByProfile();
}
