package fr.unify.person.infrastructure.persistence;

import fr.unify.person.domain.Person;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Entité JPA de la table {@code persons}, séparée strictement du domaine (ADR 0035). */
@Entity
@Table(name = "persons")
class PersonEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "last_name", nullable = false, length = Person.MAX_NAME_LENGTH)
  private String lastName;

  @Column(name = "first_name", nullable = false, length = Person.MAX_NAME_LENGTH)
  private String firstName;

  @Column(name = "birth_date", nullable = false)
  private LocalDate birthDate;

  @Column(name = "email", nullable = false, length = Person.MAX_EMAIL_LENGTH)
  private String email;

  @Column(name = "phone", length = Person.MAX_PHONE_LENGTH)
  private String phone;

  @Column(name = "anonymized", nullable = false)
  private boolean anonymized;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected PersonEntity() {
    // Requis par Hibernate.
  }

  private PersonEntity(
      UUID id,
      String lastName,
      String firstName,
      LocalDate birthDate,
      String email,
      String phone,
      boolean anonymized,
      Instant createdAt) {
    this.id = id;
    this.lastName = lastName;
    this.firstName = firstName;
    this.birthDate = birthDate;
    this.email = email;
    this.phone = phone;
    this.anonymized = anonymized;
    this.createdAt = createdAt;
  }

  static PersonEntity from(Person person) {
    return new PersonEntity(
        person.id(),
        person.lastName(),
        person.firstName(),
        person.birthDate(),
        person.email(),
        person.phone(),
        person.anonymized(),
        Instant.now());
  }

  Person toDomain() {
    return Person.reconstitute(id, lastName, firstName, birthDate, email, phone, anonymized);
  }
}
