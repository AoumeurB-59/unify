package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.domain.Profile;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataProfilePermissionRepository
    extends JpaRepository<ProfilePermissionEntity, ProfilePermissionId> {

  List<ProfilePermissionEntity> findByIdProfileIn(Collection<Profile> profiles);
}
