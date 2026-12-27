import { expect, type APIRequestContext } from '@playwright/test';

export const MAILPIT_URL = 'http://localhost:8025';

const DEFAULT_WAIT_TIMEOUT_MS = 30_000;
const POLL_INTERVAL_MS = 500;
const ACTION_BASE_URL = 'http://localhost:8180';
export const WEB_BASE_URL = 'http://localhost:5173';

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

export interface EmailWaitOptions {
  subjectPredicate?: (subject: string) => boolean;
  timeoutMs?: number;
}

function decodeEntities(value: string): string {
  return value.replace(/&amp;/g, '&').replace(/&#x2F;/g, '/');
}

function escapeRegExp(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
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

function extractLink(email: ReceivedEmail, pattern: RegExp, missingMessage: string): string {
  const match = pattern.exec(email.html) ?? pattern.exec(email.text);
  const raw = match?.[1];
  if (raw === undefined) {
    throw new Error(missingMessage);
  }
  return decodeEntities(raw);
}

function extractActionLink(email: ReceivedEmail, baseUrl = ACTION_BASE_URL): string {
  const pattern = new RegExp(
    `(${escapeRegExp(baseUrl)}[^"'\\s<>]*login-actions/action-token[^"'\\s<>]*)`,
  );
  return extractLink(email, pattern, 'Lien d’action introuvable dans l’e-mail');
}

function extractEmailChangeConfirmationLink(email: ReceivedEmail, baseUrl = WEB_BASE_URL): string {
  const pattern = new RegExp(
    `(${escapeRegExp(baseUrl)}/confirmer-email\\?[^"'\\s<>]*token=[^"'\\s<>]*)`,
  );
  return extractLink(email, pattern, 'Lien de confirmation introuvable dans l’e-mail');
}

const EMAIL_CHANGE_CONFIRMATION_LINK_PATTERN = /\/confirmer-email\?[^"'\s<>]*token=[^"'\s<>]+/;

export function containsEmailChangeConfirmationLink(email: ReceivedEmail): boolean {
  return (
    EMAIL_CHANGE_CONFIRMATION_LINK_PATTERN.test(email.html) ||
    EMAIL_CHANGE_CONFIRMATION_LINK_PATTERN.test(email.text)
  );
}

async function waitForValue<T>(
  read: () => Promise<T>,
  timeoutMs = DEFAULT_WAIT_TIMEOUT_MS,
): Promise<T> {
  const deadline = Date.now() + timeoutMs;
  for (;;) {
    try {
      return await read();
    } catch (error) {
      if (Date.now() >= deadline) {
        throw error;
      }
      await new Promise((resolve) => setTimeout(resolve, POLL_INTERVAL_MS));
    }
  }
}

/**
 * Attend l'e-mail envoyé au destinataire (Mailpit API) et renvoie son contenu.
 */
export async function waitForEmail(
  request: APIRequestContext,
  recipient: string,
  { subjectPredicate, timeoutMs }: EmailWaitOptions = {},
): Promise<ReceivedEmail> {
  return waitForValue(() => findEmail(request, recipient, subjectPredicate), timeoutMs);
}

/**
 * Attend l'e-mail envoyé au destinataire (Mailpit API), puis renvoie le lien d'action Keycloak
 * contenu dans le message (activation, définition de mot de passe).
 */
export async function waitForActionLink(
  request: APIRequestContext,
  recipient: string,
  { subjectPredicate, timeoutMs }: EmailWaitOptions = {},
): Promise<string> {
  return waitForValue(async () => {
    const email = await findEmail(request, recipient, subjectPredicate);
    return extractActionLink(email);
  }, timeoutMs);
}

/**
 * Attend l'e-mail de vérification du changement d'adresse et renvoie le lien public
 * `/confirmer-email?token=...` qu'il contient.
 */
export async function waitForEmailChangeConfirmationLink(
  request: APIRequestContext,
  recipient: string,
  { subjectPredicate, timeoutMs }: EmailWaitOptions = {},
): Promise<string> {
  return waitForValue(async () => {
    const email = await findEmail(request, recipient, subjectPredicate);
    return extractEmailChangeConfirmationLink(email);
  }, timeoutMs);
}
