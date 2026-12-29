package fr.unify.worker.infrastructure.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.unify.worker.domain.EmailChangeLanguage;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

class SmtpEmailChangeMailSenderTest {

  @Test
  void sendsLocalizedVerificationWithLinkAndReplyTo() throws Exception {
    JavaMailSender javaMailSender = mock(JavaMailSender.class);
    when(javaMailSender.createMimeMessage())
        .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    SmtpEmailChangeMailSender sender =
        new SmtpEmailChangeMailSender(
            javaMailSender,
            "no-reply@unify.test",
            "Unify",
            "support@unify.test",
            "https://web.unify.test/");

    sender.sendVerification("nouvelle@example.test", EmailChangeLanguage.AR, "jeton-abc");

    MimeMessage message = capturedMessage(javaMailSender);
    assertThat(message.getAllRecipients()[0].toString()).isEqualTo("nouvelle@example.test");
    assertThat(message.getSubject()).isEqualTo("تحقق من عنوان بريدك الإلكتروني الجديد");
    assertThat(message.getHeader("Reply-To")[0]).isEqualTo("support@unify.test");
    String content = contentOf(message);
    assertThat(content)
        .contains("lang=\"ar\"")
        .contains("dir=\"rtl\"")
        .contains("https://web.unify.test/confirmer-email?token=jeton-abc");
  }

  @Test
  void sendsFrenchNotificationWithoutLinkOrToken() throws Exception {
    JavaMailSender javaMailSender = mock(JavaMailSender.class);
    when(javaMailSender.createMimeMessage())
        .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    SmtpEmailChangeMailSender sender =
        new SmtpEmailChangeMailSender(
            javaMailSender, "no-reply@unify.test", "Unify", "", "https://web.unify.test");

    sender.sendNotification("ancienne@example.test", EmailChangeLanguage.FR);

    MimeMessage message = capturedMessage(javaMailSender);
    assertThat(message.getAllRecipients()[0].toString()).isEqualTo("ancienne@example.test");
    assertThat(message.getSubject()).isEqualTo("Demande de changement d’adresse e-mail");
    assertThat(message.getHeader("Reply-To")).isNull();
    assertThat(contentOf(message)).contains("lang=\"fr\"").doesNotContain("/confirmer-email");
  }

  @Test
  void sendsArabicNotificationAndPropagatesSmtpFailure() throws Exception {
    JavaMailSender javaMailSender = mock(JavaMailSender.class);
    when(javaMailSender.createMimeMessage())
        .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    SmtpEmailChangeMailSender sender =
        new SmtpEmailChangeMailSender(
            javaMailSender, "no-reply@unify.test", "Unify", null, "https://web.unify.test");

    sender.sendNotification("ancienne@example.test", EmailChangeLanguage.AR);
    MimeMessage message = capturedMessage(javaMailSender);
    assertThat(message.getSubject()).isEqualTo("طلب تغيير عنوان البريد الإلكتروني");
    assertThat(contentOf(message)).contains("lang=\"ar\"").contains("dir=\"rtl\"");

    doThrow(new MailSendException("SMTP indisponible"))
        .when(javaMailSender)
        .send(any(MimeMessage.class));
    assertThatThrownBy(
            () -> sender.sendNotification("ancienne@example.test", EmailChangeLanguage.FR))
        .isInstanceOf(MailSendException.class);
  }

  @Test
  void sendsEnglishVerificationWithLinkAndNoFrenchOrArabicResidue() throws Exception {
    JavaMailSender javaMailSender = mock(JavaMailSender.class);
    when(javaMailSender.createMimeMessage())
        .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    SmtpEmailChangeMailSender sender =
        new SmtpEmailChangeMailSender(
            javaMailSender,
            "no-reply@unify.test",
            "Unify",
            "support@unify.test",
            "https://web.unify.test/");

    sender.sendVerification("nouvelle.en@example.test", EmailChangeLanguage.EN, "jeton-en");

    MimeMessage message = capturedMessage(javaMailSender);
    assertThat(message.getAllRecipients()[0].toString()).isEqualTo("nouvelle.en@example.test");
    assertThat(message.getSubject()).isEqualTo("Verify your new email address");
    assertThat(message.getHeader("Reply-To")[0]).isEqualTo("support@unify.test");
    String content = contentOf(message);
    assertThat(content)
        .contains("lang=\"en\"")
        .contains("dir=\"ltr\"")
        .contains("Confirm my email address")
        .contains("https://web.unify.test/confirmer-email?token=jeton-en")
        .doesNotContain("lang=\"fr\"")
        .doesNotContain("lang=\"ar\"")
        .doesNotContain("dir=\"rtl\"")
        .doesNotContain("Bonjour")
        .doesNotContain("Vérifiez")
        .doesNotContain("Confirmer mon adresse");
    assertThat(content).matches("(?s)\\A[\\x00-\\x7F]*\\z");
  }

  @Test
  void sendsEnglishNotificationWithoutLinkOrTokenAndNoFrenchOrArabicResidue() throws Exception {
    JavaMailSender javaMailSender = mock(JavaMailSender.class);
    when(javaMailSender.createMimeMessage())
        .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    SmtpEmailChangeMailSender sender =
        new SmtpEmailChangeMailSender(
            javaMailSender, "no-reply@unify.test", "Unify", "", "https://web.unify.test");

    sender.sendNotification("ancienne.en@example.test", EmailChangeLanguage.EN);

    MimeMessage message = capturedMessage(javaMailSender);
    assertThat(message.getAllRecipients()[0].toString()).isEqualTo("ancienne.en@example.test");
    assertThat(message.getSubject()).isEqualTo("Email address change request");
    assertThat(message.getHeader("Reply-To")).isNull();
    String content = contentOf(message);
    assertThat(content)
        .contains("lang=\"en\"")
        .contains("dir=\"ltr\"")
        .contains("A request to change the email address")
        .doesNotContain("lang=\"fr\"")
        .doesNotContain("lang=\"ar\"")
        .doesNotContain("dir=\"rtl\"")
        .doesNotContain("/confirmer-email")
        .doesNotContain("Bonjour")
        .doesNotContain("Demande")
        .doesNotContain("adresse");
    assertThat(content).matches("(?s)\\A[\\x00-\\x7F]*\\z");
  }

  @Test
  void rejectsBlankConfiguration() {
    JavaMailSender javaMailSender = mock(JavaMailSender.class);

    assertThatThrownBy(
            () -> new SmtpEmailChangeMailSender(javaMailSender, " ", "Unify", "", "https://web"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            new SmtpEmailChangeMailSender(javaMailSender, "no-reply@unify.test", "Unify", "", " "))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static MimeMessage capturedMessage(JavaMailSender javaMailSender) {
    ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
    verify(javaMailSender).send(captor.capture());
    return captor.getValue();
  }

  private static String contentOf(MimeMessage message) throws Exception {
    return message.getContent().toString();
  }
}
