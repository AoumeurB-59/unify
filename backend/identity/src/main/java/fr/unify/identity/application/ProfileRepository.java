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
}
