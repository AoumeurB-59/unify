package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.domain.Profile;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataUserAccountRepository extends JpaRepository<UserAccountEntity, UUID> {

  Optional<UserAccountEntity> findBySubject(String subject);

  Optional<UserAccountEntity> findByPersonId(UUID personId);

  boolean existsByPersonId(UUID personId);

  Optional<UserAccountEntity> findFirstByProfilesContaining(Profile profile);
}
