package fr.unify.worker.application;

import fr.unify.worker.domain.EmailChangeLanguage;

/** Port sortant d'envoi SMTP des e-mails du changement d'e-mail (ADR 0029, ADR 0040). */
public interface EmailChangeMailSender {

  /** Envoie à la nouvelle adresse le lien de vérification à usage unique, dans sa langue. */
  void sendVerification(String recipient, EmailChangeLanguage language, String token);

  /** Envoie à l'ancienne adresse une notification informative sans lien ni jeton. */
  void sendNotification(String recipient, EmailChangeLanguage language);
}
