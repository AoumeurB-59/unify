package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListAuditEntriesUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000300");
  private final FakeAuditLogRepository repository = new FakeAuditLogRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private boolean authorized = true;
  private final ListAuditEntriesUseCase useCase =
      new ListAuditEntriesUseCase(
          repository,
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new AccessDeniedException("refus");
            }
          },
          personId -> "psn-" + personId);

  @Test
  void requiresAuditReadPermissionBeforeQuerying() {
    authorized = false;

    assertThatThrownBy(() -> useCase.list(0, 20, null, null, null, null))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.AUDIT_READ);
    assertThat(repository.lastQuery()).isNull();
  }

  @Test
  void translatesFiltersAndPseudonymizesPersonForQuery() {
    Instant from = Instant.parse("2026-12-21T00:00:00Z");
    Instant to = Instant.parse("2026-12-22T00:00:00Z");

    useCase.list(1, 50, from, to, AuditEventType.ACCESS_DENIED, PERSON_ID);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.AUDIT_READ);
    assertThat(repository.lastQuery())
        .isEqualTo(
            new AuditLogQuery(1, 50, from, to, AuditEventType.ACCESS_DENIED, "psn-" + PERSON_ID));
  }

  @Test
  void rejectsInvalidPaginationAndInvertedPeriod() {
    assertThatThrownBy(() -> useCase.list(-1, 101, null, null, null, null))
        .isInstanceOf(AuditValidationException.class)
        .satisfies(exception -> {
          AuditValidationException validation = (AuditValidationException) exception;
          assertThat(validation.errors())
              .containsExactlyInAnyOrder(
                  new AuditFieldError("page", AuditFieldError.OUT_OF_RANGE),
                  new AuditFieldError("size", AuditFieldError.OUT_OF_RANGE));
        });
    assertThatThrownBy(() -> useCase.list(0, 0, null, null, null, null))
        .isInstanceOf(AuditValidationException.class)
        .satisfies(exception ->
            assertThat(((AuditValidationException) exception).errors())
                .containsExactly(new AuditFieldError("size", AuditFieldError.OUT_OF_RANGE)));
    assertThatThrownBy(() ->
            useCase.list(
                0,
                20,
                Instant.parse("2026-12-22T00:00:00Z"),
                Instant.parse("2026-12-21T00:00:00Z"),
                null,
                null))
        .isInstanceOf(AuditValidationException.class)
        .satisfies(exception ->
            assertThat(((AuditValidationException) exception).errors())
                .containsExactly(new AuditFieldError("period", AuditFieldError.INVALID_PERIOD)));
    assertThat(repository.lastQuery()).isNull();
  }

  @Test
  void acceptsInclusiveFromAndNullFilters() {
    useCase.list(0, 20, null, null, null, null);

    assertThat(repository.lastQuery()).isEqualTo(new AuditLogQuery(0, 20, null, null, null, null));
  }

  @Test
  void returnsRepositoryPageUnchanged() {
    AuditEntry entry =
        AuditEntry.create(
            UUID.randomUUID(),
            Instant.parse("2026-12-21T10:00:00Z"),
            "system",
            AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
            null,
            "corr",
            java.util.Map.of(),
            null);
    AuditPageResult page = new AuditPageResult(List.of(entry), 0, 20, 1, 1);
    FakeAuditLogRepository returning = new FakeAuditLogRepository(page);
    ListAuditEntriesUseCase returningUseCase =
        new ListAuditEntriesUseCase(returning, permission -> {}, personId -> "psn");

    assertThat(returningUseCase.list(0, 20, null, null, null, null)).isEqualTo(page);
  }
}
