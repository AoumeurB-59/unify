package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetUserAccountUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000096");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final GetUserAccountUseCase useCase =
      new GetUserAccountUseCase(accounts, requiredPermissions::add);

  @Test
  void returnsAccountOfPersonWhenAuthorized() {
    UserAccount account =
        UserAccount.create(PERSON_ID, "subject-invite", Set.of(Profile.INTERVENANT));
    accounts.add(account);

    UserAccount found = useCase.getForPerson(PERSON_ID);

    assertThat(found.id()).isEqualTo(account.id());
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_READ);
  }

  @Test
  void refusesWhenPermissionIsDenied() {
    accounts.add(UserAccount.create(PERSON_ID, "subject-invite", Set.of()));
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    GetUserAccountUseCase denied = new GetUserAccountUseCase(accounts, denying);

    assertThatThrownBy(() -> denied.getForPerson(PERSON_ID))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void failsWhenPersonHasNoAccount() {
    assertThatThrownBy(() -> useCase.getForPerson(PERSON_ID))
        .isInstanceOf(AccountNotFoundException.class);
  }
}
