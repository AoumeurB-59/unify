package fr.unify.identity.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataUserAccountRepository extends JpaRepository<UserAccountEntity, UUID> {

  Optional<UserAccountEntity> findBySubject(String subject);

  boolean existsByPersonId(UUID personId);
}
