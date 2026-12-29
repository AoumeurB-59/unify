package fr.unify.identity.infrastructure.persistence;

import fr.unify.shared.domain.PermissionAction;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.util.Objects;

/** Clé composite de la table {@code profile_permissions}. */
@Embeddable
class ProfilePermissionId implements Serializable {

  @Column(name = "profile", nullable = false, length = 50)
  private String profile;

  @Column(name = "module", nullable = false, length = 100)
  private String module;

  @Column(name = "feature", nullable = false, length = 100)
  private String feature;

  @Enumerated(EnumType.STRING)
  @Column(name = "action", nullable = false, length = 20)
  private PermissionAction action;

  protected ProfilePermissionId() {
    // Requis par Hibernate.
  }

  ProfilePermissionId(String profile, String module, String feature, PermissionAction action) {
    this.profile = profile;
    this.module = module;
    this.feature = feature;
    this.action = action;
  }

  String getProfile() {
    return profile;
  }

  String getModule() {
    return module;
  }

  String getFeature() {
    return feature;
  }

  PermissionAction getAction() {
    return action;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof ProfilePermissionId that)) {
      return false;
    }
    return Objects.equals(profile, that.profile)
        && Objects.equals(module, that.module)
        && Objects.equals(feature, that.feature)
        && action == that.action;
  }

  @Override
  public int hashCode() {
    return Objects.hash(profile, module, feature, action);
  }
}
