package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.ProfileColor;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class FakeProfileRepository implements ProfileRepository {

  private final Map<String, Profile> profiles = new LinkedHashMap<>();
  private final java.util.Set<String> usedCodes = new java.util.HashSet<>();

  public static FakeProfileRepository withBuiltIns() {
    FakeProfileRepository repository = new FakeProfileRepository();
    Instant createdAt = Instant.parse("2026-01-01T00:00:00Z");
    repository.add(
        new Profile(
            Profile.ADMINISTRATEUR,
            "Administrateur",
            "مسؤول",
            "Administrator",
            null,
            null,
            null,
            ProfileColor.PRIMARY,
            true,
            createdAt));
    repository.add(
        new Profile(
            Profile.PERSONNEL_ADMINISTRATIF,
            "Personnel administratif",
            "الطاقم الإداري",
            "Administrative staff",
            null,
            null,
            null,
            ProfileColor.WARNING,
            true,
            createdAt));
    repository.add(
        new Profile(
            Profile.INTERVENANT,
            "Intervenant",
            "متدخل",
            "Instructor",
            null,
            null,
            null,
            ProfileColor.INFO,
            false,
            createdAt));
    repository.add(
        new Profile(
            Profile.ELEVE_ADHERENT,
            "Élève / Adhérent",
            "تلميذ / منخرط",
            "Student / Member",
            null,
            null,
            null,
            ProfileColor.SUCCESS,
            false,
            createdAt));
    repository.add(
        new Profile(
            Profile.PARENT_RESPONSABLE_LEGAL,
            "Parent / Responsable légal",
            "ولي الأمر / المسؤول القانوني",
            "Parent / Legal guardian",
            null,
            null,
            null,
            ProfileColor.DANGER,
            false,
            createdAt));
    return repository;
  }

  public void add(Profile profile) {
    profiles.put(profile.code(), profile);
  }

  @Override
  public List<Profile> findAll() {
    return List.copyOf(profiles.values());
  }

  @Override
  public Optional<Profile> findByCode(String code) {
    return Optional.ofNullable(profiles.get(code));
  }

  @Override
  public Map<String, Profile> findByCodes(Collection<String> codes) {
    Map<String, Profile> result = new LinkedHashMap<>();
    for (String code : codes) {
      Profile profile = profiles.get(code);
      if (profile != null) {
        result.put(code, profile);
      }
    }
    return result;
  }

  @Override
  public void create(Profile profile) {
    profiles.put(profile.code(), profile);
    usedCodes.add(profile.code());
  }

  @Override
  public boolean update(Profile profile) {
    if (!profiles.containsKey(profile.code())) {
      return false;
    }
    profiles.put(profile.code(), profile);
    return true;
  }

  @Override
  public boolean deleteByCode(String code) {
    return profiles.remove(code) != null;
  }

  @Override
  public boolean existsCodeOrHistory(String code) {
    return profiles.containsKey(code) || usedCodes.contains(code);
  }
}
