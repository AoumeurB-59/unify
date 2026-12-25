package fr.unify.person.application;

import fr.unify.person.domain.Person;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

final class FakePersonRepository implements PersonRepository {

  private final Map<UUID, Person> persons = new LinkedHashMap<>();
  private final Set<String> existingEmails = new HashSet<>();
  private final List<String> checkedEmails = new ArrayList<>();
  private final List<String> savedEmails = new ArrayList<>();
  private ListQuery lastListQuery;
  private PageResult<Person> listResult = new PageResult<>(List.of(), 0, 20, 0, 0);

  void addExistingEmail(String email) {
    existingEmails.add(email);
  }

  void add(Person person) {
    persons.put(person.id(), person);
    existingEmails.add(person.email());
  }

  void listResult(PageResult<Person> listResult) {
    this.listResult = listResult;
  }

  List<String> checkedEmails() {
    return checkedEmails;
  }

  List<String> savedEmails() {
    return savedEmails;
  }

  ListQuery lastListQuery() {
    return lastListQuery;
  }

  @Override
  public Person save(Person person) {
    savedEmails.add(person.email());
    persons.put(person.id(), person);
    return person;
  }

  @Override
  public Optional<Person> findById(UUID id) {
    return Optional.ofNullable(persons.get(id));
  }

  @Override
  public List<Person> findAll() {
    return List.copyOf(persons.values());
  }

  @Override
  public boolean existsByEmail(String email) {
    checkedEmails.add(email);
    return existingEmails.contains(email);
  }

  @Override
  public Optional<Person> findByEmail(String email) {
    return persons.values().stream().filter(person -> person.email().equals(email)).findFirst();
  }

  @Override
  public PageResult<Person> findAll(int page, int size, String search) {
    lastListQuery = new ListQuery(page, size, search);
    return listResult;
  }

  record ListQuery(int page, int size, String search) {}
}
