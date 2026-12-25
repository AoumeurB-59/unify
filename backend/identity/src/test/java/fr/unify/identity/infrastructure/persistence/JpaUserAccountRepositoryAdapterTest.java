package fr.unify.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JpaUserAccountRepositoryAdapterTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000060");

  private final SpringDataUserAccountRepository springRepository =
      mock(SpringDataUserAccountRepository.class);
  private final JpaUserAccountRepositoryAdapter adapter =
      new JpaUserAccountRepositoryAdapter(springRepository);

  @Test
  void savesAndMapsAccountWithItsProfiles() {
    when(springRepository.saveAndFlush(any(UserAccountEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    UserAccount account =
        UserAccount.create(
            PERSON_ID, "subject-42", Set.of(Profile.ADMINISTRATEUR, Profile.INTERVENANT));

    UserAccount saved = adapter.save(account);

    assertThat(saved.id()).isEqualTo(account.id());
    assertThat(saved.personId()).isEqualTo(PERSON_ID);
    assertThat(saved.subject()).isEqualTo("subject-42");
    assertThat(saved.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(saved.invitationStatus()).isEqualTo(InvitationStatus.PENDING);
    assertThat(saved.createdAt()).isEqualTo(account.createdAt());
    assertThat(saved.profiles())
        .containsExactly(Profile.ADMINISTRATEUR, Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
  }

  @Test
  void findsBySubject() {
    UserAccount account = UserAccount.create(PERSON_ID, "subject-42", Set.of());
    when(springRepository.findBySubject("subject-42"))
        .thenReturn(Optional.of(UserAccountEntity.from(account)));

    assertThat(adapter.findBySubject("subject-42"))
        .get()
        .extracting(UserAccount::id)
        .isEqualTo(account.id());
    assertThat(adapter.findBySubject("inconnu")).isEmpty();
  }

  @Test
  void findsByPersonId() {
    UserAccount account = UserAccount.create(PERSON_ID, "subject-42", Set.of());
    when(springRepository.findByPersonId(PERSON_ID))
        .thenReturn(Optional.of(UserAccountEntity.from(account)));
    when(springRepository.findByPersonId(UUID.randomUUID())).thenReturn(Optional.empty());

    assertThat(adapter.findByPersonId(PERSON_ID))
        .get()
        .extracting(UserAccount::subject)
        .isEqualTo("subject-42");
    assertThat(adapter.findByPersonId(UUID.randomUUID())).isEmpty();
  }

  @Test
  void findsAccountsByPersonIds() {
    UUID otherPersonId = UUID.randomUUID();
    UserAccount first = UserAccount.create(PERSON_ID, "subject-42", Set.of());
    UserAccount second = UserAccount.create(otherPersonId, "subject-43", Set.of());
    when(springRepository.findByPersonIdIn(List.of(PERSON_ID, otherPersonId)))
        .thenReturn(List.of(UserAccountEntity.from(first), UserAccountEntity.from(second)));

    assertThat(adapter.findByPersonIds(List.of(PERSON_ID, otherPersonId)))
        .extracting(UserAccount::subject)
        .containsExactly("subject-42", "subject-43");
  }

  @Test
  void returnsEmptyAccountsForEmptyPersonIdCollection() {
    assertThat(adapter.findByPersonIds(List.of())).isEmpty();
  }

  @Test
  void marksInvitationAcceptedAtomically() {
    UUID accountId = UUID.randomUUID();
    when(springRepository.markInvitationAccepted(
            accountId, InvitationStatus.ACCEPTED, InvitationStatus.PENDING))
        .thenReturn(1);

    assertThat(adapter.markInvitationAccepted(accountId)).isTrue();
    assertThat(adapter.markInvitationAccepted(UUID.randomUUID())).isFalse();
  }

  @Test
  void delegatesPersonExistence() {
    when(springRepository.existsByPersonId(PERSON_ID)).thenReturn(true);

    assertThat(adapter.existsByPersonId(PERSON_ID)).isTrue();
  }

  @Test
  void deletesAccountById() {
    UserAccount account = UserAccount.create(PERSON_ID, "subject-42", Set.of());

    adapter.delete(account);

    verify(springRepository).deleteById(account.id());
    verify(springRepository).flush();
  }

  @Test
  void findsAnyAccountHavingProfile() {
    UserAccount account =
        UserAccount.create(PERSON_ID, "subject-admin", Set.of(Profile.ADMINISTRATEUR));
    when(springRepository.findFirstByProfilesContaining(Profile.ADMINISTRATEUR))
        .thenReturn(Optional.of(UserAccountEntity.from(account)));
    when(springRepository.findFirstByProfilesContaining(Profile.INTERVENANT))
        .thenReturn(Optional.empty());

    assertThat(adapter.findAnyByProfile(Profile.ADMINISTRATEUR))
        .get()
        .extracting(UserAccount::subject)
        .isEqualTo("subject-admin");
    assertThat(adapter.findAnyByProfile(Profile.INTERVENANT)).isEmpty();
  }
}
