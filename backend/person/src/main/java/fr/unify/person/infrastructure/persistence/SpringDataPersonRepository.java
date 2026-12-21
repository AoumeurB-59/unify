package fr.unify.person.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataPersonRepository extends JpaRepository<PersonEntity, UUID> {

  boolean existsByEmail(String email);

  Optional<PersonEntity> findByEmail(String email);

  @Query(
      """
      select p from PersonEntity p
      where lower(p.lastName) like :pattern escape '!'
         or lower(p.firstName) like :pattern escape '!'
         or lower(p.email) like :pattern escape '!'
      """)
  Page<PersonEntity> search(@Param("pattern") String pattern, Pageable pageable);
}
