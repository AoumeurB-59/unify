package fr.unify.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.PermissionAction;
import org.junit.jupiter.api.Test;

class ProfilePermissionIdTest {

  private static final Profile PROFILE = Profile.ADMINISTRATEUR;
  private static final String MODULE = "identity";
  private static final String FEATURE = "account";
  private static final PermissionAction ACTION = PermissionAction.READ;

  @Test
  void isReflexive() {
    ProfilePermissionId key = key(PROFILE, MODULE, FEATURE, ACTION);

    assertThat(key.equals(key)).isTrue();
  }

  @Test
  void equalKeysSharingAllFourValuesAreEqualAndHaveSameHashCode() {
    ProfilePermissionId key = key(PROFILE, MODULE, FEATURE, ACTION);
    ProfilePermissionId sameKey = key(PROFILE, MODULE, FEATURE, ACTION);

    assertThat(key).isEqualTo(sameKey);
    assertThat(key).hasSameHashCodeAs(sameKey);
  }

  @Test
  void keyDiffersWhenProfileDiffers() {
    assertThat(key(PROFILE, MODULE, FEATURE, ACTION))
        .isNotEqualTo(key(Profile.ELEVE_ADHERENT, MODULE, FEATURE, ACTION));
  }

  @Test
  void keyDiffersWhenModuleDiffers() {
    assertThat(key(PROFILE, MODULE, FEATURE, ACTION))
        .isNotEqualTo(key(PROFILE, "person", FEATURE, ACTION));
  }

  @Test
  void keyDiffersWhenFeatureDiffers() {
    assertThat(key(PROFILE, MODULE, FEATURE, ACTION))
        .isNotEqualTo(key(PROFILE, MODULE, "profile", ACTION));
  }

  @Test
  void keyDiffersWhenActionDiffers() {
    assertThat(key(PROFILE, MODULE, FEATURE, ACTION))
        .isNotEqualTo(key(PROFILE, MODULE, FEATURE, PermissionAction.UPDATE));
  }

  @Test
  void isNotEqualToNull() {
    assertThat(key(PROFILE, MODULE, FEATURE, ACTION)).isNotEqualTo(null);
  }

  @Test
  void isNotEqualToObjectOfAnotherType() {
    assertThat(key(PROFILE, MODULE, FEATURE, ACTION)).isNotEqualTo("identity");
  }

  @Test
  void hashCodeIsStableAcrossCalls() {
    ProfilePermissionId key = key(PROFILE, MODULE, FEATURE, ACTION);

    assertThat(key.hashCode()).isEqualTo(key.hashCode());
  }

  @Test
  void defaultConstructorLeavesComponentsUnset() {
    ProfilePermissionId key = new ProfilePermissionId();

    assertThat(key.getProfile()).isNull();
    assertThat(key.getModule()).isNull();
    assertThat(key.getFeature()).isNull();
    assertThat(key.getAction()).isNull();
  }

  private static ProfilePermissionId key(
      Profile profile, String module, String feature, PermissionAction action) {
    return new ProfilePermissionId(profile, module, feature, action);
  }
}
