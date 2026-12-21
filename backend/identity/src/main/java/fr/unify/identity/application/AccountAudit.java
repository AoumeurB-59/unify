package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.util.Map;
import java.util.stream.Collectors;

/** Fabrique les événements d'audit liés aux invitations et au cycle de vie des comptes. */
final class AccountAudit {

  private static final String PROFILES = "profiles";
  private static final String PROFILE = "profile";
  private static final String CHANGE = "change";
  private static final String BEFORE = "before";
  private static final String AFTER = "after";
  private static final String ASSIGNED = "ASSIGNED";
  private static final String REMOVED = "REMOVED";

  private AccountAudit() {}

  /** Événement dont les détails portent les Profils du compte (invitation, création, statut…). */
  static AuditEvent profilesEvent(String actor, AuditEventType eventType, UserAccount account) {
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

  static AuditEvent profilesChangedEvent(
      String actor, UserAccount before, UserAccount after, Profile profile) {
    return new AuditEvent(
        actor,
        AuditEventType.ACCOUNT_PROFILES_CHANGED,
        after.personId(),
        Map.of(
            PROFILE,
            profile.name(),
            CHANGE,
            after.hasProfile(profile) ? ASSIGNED : REMOVED,
            BEFORE,
            profiles(before),
            AFTER,
            profiles(after)));
  }

  static AuditEvent sessionsRevokedEvent(String actor, UserAccount account) {
    return new AuditEvent(
        actor, AuditEventType.ACCOUNT_SESSIONS_REVOKED, account.personId(), Map.of());
  }
}
