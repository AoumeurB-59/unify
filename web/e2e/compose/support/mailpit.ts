import { expect, type APIRequestContext } from '@playwright/test';

export const MAILPIT_URL = 'http://localhost:8025';

interface MailpitAddress {
  Address: string;
}

interface MailpitMessageSummary {
  ID: string;
  Subject: string;
  To: MailpitAddress[];
}

interface MailpitMessagesResponse {
  messages: MailpitMessageSummary[];
}

interface MailpitMessageDetail {
  ID: string;
  HTML: string;
  Text: string;
}

export interface ReceivedEmail {
  id: string;
  subject: string;
  html: string;
  text: string;
}

function decodeEntities(value: string): string {
  return value.replace(/&amp;/g, '&').replace(/&#x2F;/g, '/');
}

async function fetchMessages(request: APIRequestContext): Promise<MailpitMessageSummary[]> {
  const response = await request.get(`${MAILPIT_URL}/api/v1/messages`);
  expect(response.ok()).toBe(true);
  const body = (await response.json()) as MailpitMessagesResponse;
  return body.messages;
}

async function fetchDetail(request: APIRequestContext, id: string): Promise<MailpitMessageDetail> {
  const response = await request.get(`${MAILPIT_URL}/api/v1/message/${encodeURIComponent(id)}`);
  expect(response.ok()).toBe(true);
  return (await response.json()) as MailpitMessageDetail;
}

async function findEmail(
  request: APIRequestContext,
  recipient: string,
  predicate?: (subject: string) => boolean,
): Promise<ReceivedEmail> {
  const normalizedRecipient = recipient.toLowerCase();
  const summaries = await fetchMessages(request);
  const matches = summaries.filter(
    (summary) =>
      summary.To.some((to) => to.Address.toLowerCase() === normalizedRecipient) &&
      (predicate === undefined || predicate(summary.Subject)),
  );
  const last = matches.at(-1);
  if (last === undefined) {
    throw new Error(`Aucun e-mail reçu par ${recipient} dans Mailpit`);
  }
  const detail = await fetchDetail(request, last.ID);
  return { id: last.ID, subject: last.Subject, html: detail.HTML, text: detail.Text };
}

function extractActionLink(email: ReceivedEmail, baseUrl = 'http://localhost:8180'): string {
  const pattern = new RegExp(
    `(${baseUrl.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}[^"'\\s<>]*login-actions/action-token[^"'\\s<>]*)`,
  );
  const match = pattern.exec(email.html) ?? pattern.exec(email.text);
  const raw = match?.[1];
  if (raw === undefined) {
    throw new Error('Lien d’action introuvable dans l’e-mail');
  }
  return decodeEntities(raw);
}

/**
 * Attend l'e-mail envoyé au destinataire (Mailpit API), puis renvoie le lien d'action Keycloak
 * contenu dans le message (activation, définition de mot de passe).
 */
export async function waitForActionLink(
  request: APIRequestContext,
  recipient: string,
  { subjectPredicate, timeoutMs = 30_000 }: ActionLinkOptions = {},
): Promise<string> {
  const deadline = Date.now() + timeoutMs;
  for (;;) {
    try {
      const email = await findEmail(request, recipient, subjectPredicate);
      return extractActionLink(email);
    } catch (error) {
      if (Date.now() >= deadline) {
        throw error;
      }
      await new Promise((resolve) => setTimeout(resolve, 500));
    }
  }
}

export interface ActionLinkOptions {
  subjectPredicate?: (subject: string) => boolean;
  timeoutMs?: number;
}
