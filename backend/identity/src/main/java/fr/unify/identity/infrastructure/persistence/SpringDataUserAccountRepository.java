package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.domain.InvitationStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataUserAccountRepository extends JpaRepository<UserAccountEntity, UUID> {

  Optional<UserAccountEntity> findBySubject(String subject);

  Optional<UserAccountEntity> findByPersonId(UUID personId);

  List<UserAccountEntity> findByPersonIdIn(Collection<UUID> personIds);

  boolean existsByPersonId(UUID personId);

  Optional<UserAccountEntity> findFirstByProfilesContaining(String profile);

  List<UserAccountEntity> findAllByProfilesContaining(String profile);

  @Query(
      value = "select profile, count(*) from user_account_profiles group by profile",
      nativeQuery = true)
  List<Object[]> countAccountsByProfile();

  @Modifying(clearAutomatically = true)
  @Query(
      "update UserAccountEntity a set a.invitationStatus = :accepted"
          + " where a.id = :id and a.invitationStatus = :pending")
  int markInvitationAccepted(
      @Param("id") UUID id,
      @Param("accepted") InvitationStatus accepted,
      @Param("pending") InvitationStatus pending);
}
