package fr.unify.identity.application;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

final class FakePersonEmailDirectoryPort implements PersonEmailDirectoryPort {

  private final Map<UUID, PersonEmailInfo> persons = new LinkedHashMap<>();

  void put(UUID personId, String email) {
    persons.put(personId, new PersonEmailInfo(email, false));
  }

  void putAnonymized(UUID personId, String email) {
    persons.put(personId, new PersonEmailInfo(email, true));
  }

  @Override
  public Optional<PersonEmailInfo> findByPersonId(UUID personId) {
    return Optional.ofNullable(persons.get(personId));
  }

  @Override
  public boolean existsByEmailOtherThan(String email, UUID personId) {
    return persons.entrySet().stream()
        .anyMatch(entry ->
            !entry.getKey().equals(Objects.requireNonNull(personId, "personId"))
                && entry.getValue().email().equals(email));
  }
}
