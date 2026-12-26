package fr.unify.shared.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class EmailChangeJobsTest {

  private static final UUID REQUEST_ID = UUID.fromString("00000000-0000-0000-0000-000000000901");

  @Test
  void publishesMinimalPayloadWithOnlyRequestIdAndKeyTiedToIt() {
    DomainEvent verification = EmailChangeJobs.verification(REQUEST_ID);
    DomainEvent notification = EmailChangeJobs.notification(REQUEST_ID);

    assertThat(verification.type()).isEqualTo(EmailChangeJobType.EMAIL_CHANGE_VERIFICATION.name());
    assertThat(notification.type()).isEqualTo(EmailChangeJobType.EMAIL_CHANGE_NOTIFICATION.name());
    assertThat(verification.idempotencyKey()).isEqualTo(REQUEST_ID.toString());
    assertThat(notification.idempotencyKey()).isEqualTo(REQUEST_ID.toString());
    assertThat(verification.payload())
        .containsExactlyEntriesOf(
            java.util.Map.of(EmailChangeJobs.REQUEST_ID, REQUEST_ID.toString()));
    assertThat(notification.payload())
        .containsExactlyEntriesOf(
            java.util.Map.of(EmailChangeJobs.REQUEST_ID, REQUEST_ID.toString()));
  }

  @Test
  void rejectsMissingRequestId() {
    assertThatThrownBy(() -> EmailChangeJobs.verification(null))
        .isInstanceOf(NullPointerException.class);
  }
}
