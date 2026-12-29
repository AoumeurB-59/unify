package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Port sortant de persistance du catalogue des Profils (ADR 0043). */
public interface ProfileRepository {

  /** Retourne tous les Profils (intégrés et personnalisés), sans ordre garanti. */
  List<Profile> findAll();

  /** Retrouve un Profil par son code exact. */
  Optional<Profile> findByCode(String code);

  /** Retrouve les Profils correspondant aux codes demandés (les codes inconnus sont ignorés). */
  Map<String, Profile> findByCodes(Collection<String> codes);

  /** Enregistre un nouveau Profil personnalisé. */
  void create(Profile profile);

  /** Met à jour les champs mutables d'un Profil existant sans changer son code ni sa date. */
  boolean update(Profile profile);

  /** Supprime un Profil et retourne {@code true} si une ligne a été supprimée. */
  boolean deleteByCode(String code);

  /**
   * Indique si un code est déjà porté par un Profil ou a déjà été utilisé par un Profil supprimé
   * (historique de la matrice ou journal d'audit), afin qu'un code ne soit jamais réattribué.
   */
  boolean existsCodeOrHistory(String code);
}
