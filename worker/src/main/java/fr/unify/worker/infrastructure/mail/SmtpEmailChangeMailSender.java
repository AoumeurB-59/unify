package fr.unify.worker.infrastructure.mail;

import fr.unify.worker.application.EmailChangeMailSender;
import fr.unify.worker.domain.EmailChangeLanguage;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * Adaptateur d'envoi SMTP des e-mails de changement d'e-mail via Spring Mail (ADR 0029, ADR 0040).
 * Les modèles localisés français, arabe RTL et anglais sont embarqués dans les ressources du worker
 * ; seuls le lien de vérification (avec le jeton à usage unique) est injecté dans le message de
 * vérification.
 */
public class SmtpEmailChangeMailSender implements EmailChangeMailSender {

  private static final String VERIFICATION_SUBJECT_FR = "Vérifiez votre nouvelle adresse e-mail";
  private static final String VERIFICATION_SUBJECT_AR = "تحقق من عنوان بريدك الإلكتروني الجديد";
  private static final String VERIFICATION_SUBJECT_EN = "Verify your new email address";
  private static final String NOTIFICATION_SUBJECT_FR = "Demande de changement d’adresse e-mail";
  private static final String NOTIFICATION_SUBJECT_AR = "طلب تغيير عنوان البريد الإلكتروني";
  private static final String NOTIFICATION_SUBJECT_EN = "Email address change request";

  private final JavaMailSender mailSender;
  private final String from;
  private final String fromName;
  private final String replyTo;
  private final String webBaseUrl;
  private final Map<EmailChangeLanguage, LocalizedEmail> verificationEmails;
  private final Map<EmailChangeLanguage, LocalizedEmail> notificationEmails;

  public SmtpEmailChangeMailSender(
      JavaMailSender mailSender, String from, String fromName, String replyTo, String webBaseUrl) {
    this.mailSender = Objects.requireNonNull(mailSender, "mailSender");
    this.from = requireNonBlank(from, "from");
    this.fromName = Objects.requireNonNull(fromName, "fromName");
    this.replyTo = replyTo == null ? "" : replyTo.trim();
    String base = requireNonBlank(webBaseUrl, "webBaseUrl");
    this.webBaseUrl = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    this.verificationEmails =
        Map.of(
            EmailChangeLanguage.FR,
                new LocalizedEmail(VERIFICATION_SUBJECT_FR, load("email/verification-fr.html")),
            EmailChangeLanguage.AR,
                new LocalizedEmail(VERIFICATION_SUBJECT_AR, load("email/verification-ar.html")),
            EmailChangeLanguage.EN,
                new LocalizedEmail(VERIFICATION_SUBJECT_EN, load("email/verification-en.html")));
    this.notificationEmails =
        Map.of(
            EmailChangeLanguage.FR,
                new LocalizedEmail(NOTIFICATION_SUBJECT_FR, load("email/notification-fr.html")),
            EmailChangeLanguage.AR,
                new LocalizedEmail(NOTIFICATION_SUBJECT_AR, load("email/notification-ar.html")),
            EmailChangeLanguage.EN,
                new LocalizedEmail(NOTIFICATION_SUBJECT_EN, load("email/notification-en.html")));
  }

  @Override
  public void sendVerification(String recipient, EmailChangeLanguage language, String token) {
    Objects.requireNonNull(recipient, "recipient");
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(token, "token");
    LocalizedEmail email = verificationEmails.get(language);
    String html = email.html().replace("{{link}}", webBaseUrl + "/confirmer-email?token=" + token);
    send(recipient, email.subject(), html);
  }

  @Override
  public void sendNotification(String recipient, EmailChangeLanguage language) {
    Objects.requireNonNull(recipient, "recipient");
    Objects.requireNonNull(language, "language");
    LocalizedEmail email = notificationEmails.get(language);
    send(recipient, email.subject(), email.html());
  }

  private record LocalizedEmail(String subject, String html) {}

  private void send(String recipient, String subject, String html) {
    try {
      MimeMessage message = mailSender.createMimeMessage();
      MimeMessageHelper helper =
          new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
      helper.setFrom(from, fromName);
      if (!replyTo.isEmpty()) {
        helper.setReplyTo(replyTo);
      }
      helper.setTo(recipient);
      helper.setSubject(subject);
      helper.setText(html, true);
      mailSender.send(message);
    } catch (MessagingException | IOException exception) {
      throw new IllegalStateException("Préparation de l'e-mail technique impossible", exception);
    }
  }

  private static String load(String resourcePath) {
    try (InputStream stream = new ClassPathResource(resourcePath).getInputStream()) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException exception) {
      throw new IllegalStateException("Modèle d'e-mail introuvable : " + resourcePath, exception);
    }
  }

  private static String requireNonBlank(String value, String name) {
    Objects.requireNonNull(value, name);
    if (value.isBlank()) {
      throw new IllegalArgumentException("Le paramètre " + name + " ne peut pas être vide");
    }
    return value.trim();
  }
}
