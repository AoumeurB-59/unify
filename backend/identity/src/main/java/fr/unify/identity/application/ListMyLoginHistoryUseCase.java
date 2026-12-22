package fr.unify.identity.application;

import fr.unify.identity.domain.UserAccount;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Cas d'usage « historique de mes connexions » : tout utilisateur authentifié consulte ses propres
 * événements d'authentification (connexions, MFA, codes de secours, réinitialisation du mot de
 * passe), jamais ceux d'un autre utilisateur (ADR 0034). Le périmètre est déduit du sujet du jeton
 * authentifié et jamais d'un paramètre client.
 */
public final class ListMyLoginHistoryUseCase {

  public static final int MAX_PAGE_SIZE = 100;

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final PersonPseudonymizer pseudonymizer;
  private final AuditLogRepository repository;
  private final AuditLogRecorder auditLog;
  private final AcceptPendingInvitationUseCase acceptPendingInvitation;

  public ListMyLoginHistoryUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonPseudonymizer pseudonymizer,
      AuditLogRepository repository,
      AuditLogRecorder auditLog,
      AcceptPendingInvitationUseCase acceptPendingInvitation) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.pseudonymizer = Objects.requireNonNull(pseudonymizer, "pseudonymizer");
    this.repository = Objects.requireNonNull(repository, "repository");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.acceptPendingInvitation =
        Objects.requireNonNull(acceptPendingInvitation, "acceptPendingInvitation");
  }

  public AuditPageResult list(int page, int size) {
    String subject = AccountAccess.requireSubject(currentSubject, auditLog);
    List<AuditFieldError> errors = new ArrayList<>();
    if (page < 0) {
      errors.add(new AuditFieldError("page", AuditFieldError.OUT_OF_RANGE));
    }
    if (size < 1 || size > MAX_PAGE_SIZE) {
      errors.add(new AuditFieldError("size", AuditFieldError.OUT_OF_RANGE));
    }
    if (!errors.isEmpty()) {
      throw new AuditValidationException(errors);
    }
    UserAccount account =
        accounts.findBySubject(subject).orElseThrow(() -> new AccountNotFoundException(subject));
    AccountAccess.requireActive(subject, account, auditLog);
    UserAccount resolved = acceptPendingInvitation.acceptIfPending(subject, account);
    String personPseudonym = pseudonymizer.pseudonymize(resolved.personId());
    return repository.searchAuthenticationEvents(personPseudonym, page, size);
  }
}
