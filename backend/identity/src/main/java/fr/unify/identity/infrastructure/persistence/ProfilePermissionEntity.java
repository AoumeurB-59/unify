package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Entité JPA de la table {@code profile_permissions} (matrice Profil → permissions, ADR 0021). */
@Entity
@Table(name = "profile_permissions")
class ProfilePermissionEntity {

  @EmbeddedId private ProfilePermissionId id;

  protected ProfilePermissionEntity() {
    // Requis par Hibernate.
  }

  ProfilePermissionEntity(ProfilePermissionId id) {
    this.id = id;
  }

  Profile profile() {
    return id.getProfile();
  }

  Permission toPermission() {
    return new Permission(id.getModule(), id.getFeature(), id.getAction());
  }
}
