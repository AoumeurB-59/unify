package fr.unify.worker.infrastructure.mail;

import fr.unify.worker.application.EmailChangeMailSender;
import fr.unify.worker.domain.EmailChangeLanguage;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * Adaptateur d'envoi SMTP des e-mails de changement d'e-mail via Spring Mail (ADR 0029, ADR 0040).
 * Les modèles localisés français/arabe RTL sont embarqués dans les ressources du worker ; seuls le
 * lien de vérification (avec le jeton à usage unique) est injecté dans le message de vérification.
 */
public class SmtpEmailChangeMailSender implements EmailChangeMailSender {

  private static final String VERIFICATION_SUBJECT_FR = "Vérifiez votre nouvelle adresse e-mail";
  private static final String VERIFICATION_SUBJECT_AR = "تحقق من عنوان بريدك الإلكتروني الجديد";
  private static final String NOTIFICATION_SUBJECT_FR = "Demande de changement d’adresse e-mail";
  private static final String NOTIFICATION_SUBJECT_AR = "طلب تغيير عنوان البريد الإلكتروني";

  private final JavaMailSender mailSender;
  private final String from;
  private final String fromName;
  private final String replyTo;
  private final String webBaseUrl;
  private final String verificationFr;
  private final String verificationAr;
  private final String notificationFr;
  private final String notificationAr;

  public SmtpEmailChangeMailSender(
      JavaMailSender mailSender, String from, String fromName, String replyTo, String webBaseUrl) {
    this.mailSender = Objects.requireNonNull(mailSender, "mailSender");
    this.from = requireNonBlank(from, "from");
    this.fromName = Objects.requireNonNull(fromName, "fromName");
    this.replyTo = replyTo == null ? "" : replyTo.trim();
    String base = requireNonBlank(webBaseUrl, "webBaseUrl");
    this.webBaseUrl = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    this.verificationFr = load("email/verification-fr.html");
    this.verificationAr = load("email/verification-ar.html");
    this.notificationFr = load("email/notification-fr.html");
    this.notificationAr = load("email/notification-ar.html");
  }

  @Override
  public void sendVerification(String recipient, EmailChangeLanguage language, String token) {
    Objects.requireNonNull(recipient, "recipient");
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(token, "token");
    boolean arabic = language == EmailChangeLanguage.AR;
    String html =
        (arabic ? verificationAr : verificationFr)
            .replace("{{link}}", webBaseUrl + "/confirmer-email?token=" + token);
    send(recipient, arabic ? VERIFICATION_SUBJECT_AR : VERIFICATION_SUBJECT_FR, html);
  }

  @Override
  public void sendNotification(String recipient, EmailChangeLanguage language) {
    Objects.requireNonNull(recipient, "recipient");
    Objects.requireNonNull(language, "language");
    boolean arabic = language == EmailChangeLanguage.AR;
    send(
        recipient,
        arabic ? NOTIFICATION_SUBJECT_AR : NOTIFICATION_SUBJECT_FR,
        arabic ? notificationAr : notificationFr);
  }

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
