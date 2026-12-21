package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.util.Map;
import java.util.stream.Collectors;

/** Fabrique les événements d'audit liés aux invitations et au cycle de vie des comptes. */
final class AccountAudit {

  private static final String PROFILES = "profiles";

  private AccountAudit() {}

  static AuditEvent invitationEvent(String actor, AuditEventType eventType, UserAccount account) {
    return new AuditEvent(
        actor, eventType, account.personId(), Map.of(PROFILES, profiles(account)));
  }

  static String requireAuthenticatedActor(CurrentSubjectPort currentSubject) {
    return currentSubject
        .currentSubject()
        .orElseThrow(() -> new IllegalStateException("Aucun sujet authentifié"));
  }

  static String profiles(UserAccount account) {
    return account.profiles().stream().map(Profile::name).collect(Collectors.joining(","));
  }
}
