import {
  expect,
  test,
  type APIRequestContext,
  type Browser,
  type BrowserContext,
  type Page,
} from '@playwright/test';
import {
  WEB_BASE_URL as WEB_URL,
  containsEmailChangeConfirmationLink,
  waitForActionLink,
  waitForEmail,
  waitForEmailChangeConfirmationLink,
} from './support/mailpit';
import { totpCode } from './support/totp';

const API_URL = 'http://localhost:8080';

const ADMIN_EMAIL = 'admin.premier@example.test';
const INVITEE_EMAIL = 'invite.e2e@example.test';
const NEW_EMAIL = 'invite.nouvelle@example.test';
const PASSWORD = 'Phrase-de-passe-Unify-2026!';
const EMAIL_CHANGE_VERIFICATION_SUBJECT = 'Vérifiez votre nouvelle adresse e-mail';
const EMAIL_CHANGE_NOTIFICATION_SUBJECT = 'Demande de changement d’adresse e-mail';

const usedTotpCodes = new Map<string, Set<string>>();

const TOTP_PERIOD_MS = 30_000;

async function nextTotpCode(secret: string): Promise<string> {
  const used = usedTotpCodes.get(secret) ?? new Set<string>();
  usedTotpCodes.set(secret, used);
  for (;;) {
    const now = Date.now();
    const code = totpCode(secret, { now });
    if (!used.has(code)) {
      used.add(code);
      return code;
    }
    // Un code TOTP n'est valable que pour sa fenêtre courante : attendre la suivante
    // plutôt que d'envoyer un code futur que Keycloak refuserait.
    const waitMs = TOTP_PERIOD_MS - (now % TOTP_PERIOD_MS) + 250;
    await new Promise((resolve) => setTimeout(resolve, waitMs));
  }
}

async function readAccessToken(page: Page): Promise<string> {
  const token = await page.evaluate(() => {
    const key = Object.keys(window.sessionStorage).find((item) => item.startsWith('oidc.user:'));
    if (key === undefined) {
      return null;
    }
    const raw = window.sessionStorage.getItem(key);
    if (raw === null) {
      return null;
    }
    const parsed: unknown = JSON.parse(raw);
    if (typeof parsed !== 'object' || parsed === null || !('access_token' in parsed)) {
      return null;
    }
    const value: unknown = parsed.access_token;
    return typeof value === 'string' ? value : null;
  });
  if (token === null) {
    throw new Error('Jeton d’accès introuvable dans sessionStorage');
  }
  return token;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function requireString(record: Record<string, unknown>, field: string): string {
  const value = record[field];
  if (typeof value !== 'string') {
    throw new Error(`Champ ${field} absent ou invalide`);
  }
  return value;
}

function subjectFromAccessToken(token: string): string {
  const payload = token.split('.')[1];
  if (payload === undefined) {
    throw new Error('Charge utile du jeton d’accès introuvable');
  }
  const decoded: unknown = JSON.parse(Buffer.from(payload, 'base64url').toString('utf8'));
  if (!isRecord(decoded) || typeof decoded.sub !== 'string') {
    throw new Error('Sujet du jeton d’accès introuvable');
  }
  return decoded.sub;
}

async function getJsonRecord(
  request: APIRequestContext,
  path: string,
  accessToken: string,
): Promise<Record<string, unknown>> {
  const response = await request.get(`${API_URL}${path}`, {
    headers: { Authorization: `Bearer ${accessToken}` },
  });
  expect(response.status()).toBe(200);
  const body: unknown = await response.json();
  if (!isRecord(body)) {
    throw new Error(`Réponse JSON invalide pour ${path}`);
  }
  return body;
}

function auditItems(body: unknown): Record<string, unknown>[] {
  if (!isRecord(body) || !Array.isArray(body.items)) {
    throw new Error('Réponse du journal d’audit invalide');
  }
  const items = body.items as unknown[];
  return items.filter(isRecord);
}

function emailSection(page: Page) {
  return page.getByRole('region', { name: 'Adresse e-mail' });
}

async function resetBrowserSession(context: BrowserContext, page: Page): Promise<void> {
  await context.clearCookies();
  await page.evaluate(() => {
    window.sessionStorage.clear();
  });
}

async function requestEmailChangeFromProfile(
  page: Page,
  currentEmail: string,
  newEmail: string,
): Promise<void> {
  const section = emailSection(page);
  await expect(section.getByText(currentEmail)).toBeVisible();
  await section.getByRole('button', { name: 'Modifier l’e-mail' }).click();
  await section.getByLabel('Nouvelle adresse e-mail').fill(newEmail);
  await section.getByRole('button', { name: 'Enregistrer' }).click();
}

async function expectLoginRefused(
  browser: Browser,
  email: string,
  password: string,
): Promise<void> {
  const context = await browser.newContext();
  const page = await context.newPage();
  try {
    await startSpaLogin(page, email, password);
    await expect(
      page.locator('#input-error, .kc-feedback-text, .pf-v5-c-alert.pf-m-danger').first(),
    ).toBeVisible();
    await expect(page.locator('#username')).toBeVisible();
    await expect(page.locator('#kc-login')).toBeVisible();
    expect(new URL(page.url()).port).toBe('8180');
  } finally {
    await context.close();
  }
}

async function dashboardVisible(page: Page): Promise<void> {
  await expect(page.getByRole('heading', { name: 'Tableau de bord', level: 2 })).toBeVisible();
}

async function activateAccountFromMailpit(
  page: Page,
  request: APIRequestContext,
  email: string,
): Promise<void> {
  const link = await waitForActionLink(request, email);
  await page.goto(link);
  await page.getByRole('link', { name: /continuer/i }).click();
  await expect(page.locator('#password-new')).toBeVisible();
  await page.fill('#password-new', PASSWORD);
  await page.fill('#password-confirm', PASSWORD);
  await page.click('#kc-submit');
  // Keycloak propose ensuite CONFIGURE_TOTP dans le flux d'action : on l'abandonne pour
  // que l'activation du MFA se déroule à la première connexion via la SPA.
  await expect(page.locator('#totp')).toBeVisible();
}

async function fillKeycloakCredentials(page: Page, email: string, password: string): Promise<void> {
  await expect(page.locator('#username')).toBeVisible();
  await page.fill('#username', email);
  await page.fill('#password', password);
  await page.click('#kc-login');
  await page.waitForLoadState('networkidle');
}

async function completeTotpSetup(page: Page): Promise<string> {
  await expect(page.locator('#totpSecret')).toBeAttached();
  const secret = await page.locator('#totpSecret').inputValue();
  await page.fill('#totp', await nextTotpCode(secret));
  await page.fill('#userLabel', 'E2E Unify');
  await page.click('#saveTOTPBtn');
  await expect(page.locator('#kcRecoveryCodesConfirmationCheck')).toBeVisible();
  await page.locator('#kcRecoveryCodesConfirmationCheck').check();
  await page.click('#saveRecoveryAuthnCodesBtn');
  await page.waitForURL((url) => url.origin === WEB_URL && url.pathname === '/', {
    timeout: 30_000,
  });
  await dashboardVisible(page);
  return secret;
}

async function startSpaLogin(page: Page, email: string, password: string): Promise<void> {
  await page.goto(WEB_URL);
  await page.getByRole('button', { name: 'Se connecter' }).click();
  await page.waitForURL((url) => url.port === '8180', { timeout: 30_000 });
  await page.waitForLoadState('domcontentloaded');
  if ((await page.locator('#username').count()) > 0) {
    await fillKeycloakCredentials(page, email, password);
  }
}

async function logoutFromSpa(page: Page): Promise<void> {
  await Promise.all([
    page
      .waitForResponse((response) => response.url().includes('/openid-connect/logout'), {
        timeout: 30_000,
      })
      .catch(() => null),
    page.getByRole('button', { name: 'Se déconnecter' }).click(),
  ]);
  await page.waitForURL((url) => url.origin === WEB_URL && url.pathname === '/', {
    timeout: 30_000,
  });
  await page.waitForLoadState('networkidle');
  await expect(page.getByRole('button', { name: 'Se connecter' })).toBeVisible();
}

async function loginWithTotp(
  page: Page,
  email: string,
  password: string,
  secret: string,
): Promise<void> {
  await startSpaLogin(page, email, password);
  await expect(page.locator('#otp')).toBeVisible();
  await page.fill('#otp', await nextTotpCode(secret));
  await page.click('#kc-login');
  await page.waitForURL((url) => url.origin === WEB_URL && url.pathname === '/', {
    timeout: 30_000,
  });
  await dashboardVisible(page);
}

async function activateAndLoginWithTotp(
  page: Page,
  request: APIRequestContext,
  email: string,
): Promise<string> {
  await activateAccountFromMailpit(page, request, email);
  await startSpaLogin(page, email, PASSWORD);
  const secret = await completeTotpSetup(page);
  await logoutFromSpa(page);
  await loginWithTotp(page, email, PASSWORD, secret);
  return secret;
}

async function expectAuditEvent(page: Page, eventType: string, label: string): Promise<void> {
  await expect
    .poll(
      async () => {
        await page.locator('#audit-event-type').selectOption(eventType);
        await page.getByRole('button', { name: 'Filtrer' }).click();
        await page.waitForTimeout(300);
        return page.locator('body').innerText();
      },
      { timeout: 30_000, intervals: [500, 1_000, 2_000] },
    )
    .toContain(label);
}

test.describe.configure({ mode: 'serial' });

test('parcours E2E complet sur la pile réelle (lot 1 et changement d’e-mail vérifié)', async ({
  browser,
  request,
}) => {
  const adminContext = await browser.newContext();
  const adminPage = await adminContext.newPage();
  const inviteeContext = await browser.newContext();
  const inviteePage = await inviteeContext.newPage();

  let inviteeSecret = '';
  let inviteeTokenBeforeChange = '';
  let confirmationLink = '';
  let personId = '';

  await test.step('Administrateur amorcé : activation, mot de passe, CONFIGURE_TOTP et reconnexion', async () => {
    await activateAndLoginWithTotp(adminPage, request, ADMIN_EMAIL);

    await expect(adminPage.getByText('Bonjour Premier')).toBeVisible();
    const nav = adminPage.getByRole('navigation', { name: 'Navigation principale' });
    await expect(nav.getByRole('link', { name: 'Personnes' })).toBeVisible();
    await expect(nav.getByRole('link', { name: 'Journal d’audit' })).toBeVisible();
    await expect(adminPage.locator('body')).toContainText('Administrateur');
    await expect(adminPage.locator('body')).toContainText('Élève / Adhérent');
  });

  await test.step('L’Administrateur crée une Personne et invite son Compte utilisateur', async () => {
    await adminPage
      .getByRole('navigation', { name: 'Navigation principale' })
      .getByRole('link', { name: 'Personnes' })
      .click();
    await expect(adminPage.getByRole('heading', { name: 'Personnes', level: 2 })).toBeVisible();
    await adminPage.getByRole('button', { name: 'Créer une Personne' }).click();
    await expect(adminPage.getByRole('heading', { name: 'Créer une Personne' })).toBeVisible();

    await adminPage.fill('#lastName', 'Invité');
    await adminPage.fill('#firstName', 'Camille');
    await adminPage.fill('#birthDate', '1991-06-15');
    await adminPage.fill('#email', INVITEE_EMAIL);
    await adminPage.fill('#phone', '+33 6 11 22 33 44');
    await adminPage.getByRole('button', { name: 'Créer la Personne' }).click();

    await adminPage.waitForURL(/\/personnes\/[0-9a-f-]{36}$/);
    await expect(adminPage.getByRole('heading', { name: 'Fiche de la Personne' })).toBeVisible();
    await expect(adminPage.locator('body')).toContainText(INVITEE_EMAIL);

    const selfService = adminPage.locator('input[type="checkbox"][name="ELEVE_ADHERENT"]');
    await expect(selfService).toBeChecked();
    await expect(selfService).toBeDisabled();
    await adminPage.locator('input[type="checkbox"][name="PERSONNEL_ADMINISTRATIF"]').check();
    await adminPage.getByRole('button', { name: /Envoyer l.invitation/i }).click();

    await expect(adminPage.getByText('Invitation envoyée.')).toBeVisible();
    await expect(adminPage.locator('body')).toContainText('Personnel administratif');
    await expect(adminPage.locator('body')).toContainText('Invitation en attente');
  });

  await test.step('L’invité active son compte, configure son MFA TOTP et se reconnecte', async () => {
    inviteeSecret = await activateAndLoginWithTotp(inviteePage, request, INVITEE_EMAIL);

    await expect(inviteePage.getByText('Bonjour Camille')).toBeVisible();
    await expect(inviteePage.locator('body')).toContainText('Personnel administratif');
    await expect(
      inviteePage
        .getByRole('navigation', { name: 'Navigation principale' })
        .getByRole('link', { name: 'Personnes' }),
    ).toHaveCount(0);
  });

  await test.step('Accès autorisé (200), accès refusé (403) et appel sans jeton (401)', async () => {
    await dashboardVisible(inviteePage);
    const inviteeToken = await readAccessToken(inviteePage);

    const me = await request.get(`${API_URL}/api/v1/me`, {
      headers: { Authorization: `Bearer ${inviteeToken}` },
    });
    expect(me.status()).toBe(200);
    const profile: unknown = await me.json();
    expect(JSON.stringify(profile)).toContain('PERSONNEL_ADMINISTRATIF');

    for (const path of ['/api/v1/audit-log', '/api/v1/persons']) {
      const forbidden = await request.get(`${API_URL}${path}`, {
        headers: { Authorization: `Bearer ${inviteeToken}` },
      });
      expect(forbidden.status()).toBe(403);
      const error: unknown = await forbidden.json();
      expect(JSON.stringify(error)).toContain('ACCESS_DENIED');
    }

    const anonymous = await request.get(`${API_URL}/api/v1/me`);
    expect(anonymous.status()).toBe(401);
  });

  await test.step('L’Administrateur révoque les sessions de l’invité (401 immédiat)', async () => {
    await adminPage.getByRole('button', { name: 'Révoquer les sessions actives' }).click();
    const dialog = adminPage.getByRole('dialog');
    await expect(dialog).toBeVisible();
    await expect(dialog).toContainText('Confirmer la révocation des sessions');
    await dialog.getByRole('button', { name: 'Confirmer' }).click();
    await expect(adminPage.getByText('Sessions actives révoquées.')).toBeVisible();

    const inviteeToken = await readAccessToken(inviteePage);
    const refused = await request.get(`${API_URL}/api/v1/me`, {
      headers: { Authorization: `Bearer ${inviteeToken}` },
    });
    expect(refused.status()).toBe(401);
  });

  await test.step('L’Administrateur consulte le journal d’audit et y trouve les traces', async () => {
    await adminPage
      .getByRole('navigation', { name: 'Navigation principale' })
      .getByRole('link', { name: 'Journal d’audit' })
      .click();
    await expect(adminPage.getByRole('heading', { name: 'Journal d’audit' })).toBeVisible();

    await expectAuditEvent(
      adminPage,
      'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
      'Premier administrateur initialisé',
    );
    await expectAuditEvent(adminPage, 'ACCOUNT_CREATED', 'Compte créé');
    await expectAuditEvent(adminPage, 'INVITATION_SENT', 'Invitation envoyée');
    await expectAuditEvent(adminPage, 'INVITATION_ACCEPTED', 'Invitation acceptée');
    await expectAuditEvent(adminPage, 'ACCOUNT_SESSIONS_REVOKED', 'Sessions du compte révoquées');
    await expectAuditEvent(adminPage, 'ACCESS_DENIED', 'Accès refusé');
    await expectAuditEvent(adminPage, 'LOGIN_SUCCEEDED', 'Connexion réussie');
  });

  await test.step('Bascule en arabe : direction RTL et textes arabes', async () => {
    await adminPage.locator('#language-select').selectOption('ar');
    await expect(adminPage.locator('html')).toHaveAttribute('dir', 'rtl');
    await expect(adminPage.locator('html')).toHaveAttribute('lang', 'ar');
    await expect(adminPage.locator('html')).toContainText('سجل التدقيق');

    await adminPage.goto(WEB_URL);
    await expect(adminPage.locator('html')).toHaveAttribute('dir', 'rtl');
    await expect(adminPage.getByRole('heading', { name: 'لوحة التحكم', level: 2 })).toBeVisible();
    await expect(adminPage.getByText('مرحبًا Premier')).toBeVisible();
  });

  await test.step('L’invité consulte son historique de connexions sur /profil', async () => {
    await resetBrowserSession(inviteeContext, inviteePage);
    await loginWithTotp(inviteePage, INVITEE_EMAIL, PASSWORD, inviteeSecret);

    await expect
      .poll(
        async () => {
          await inviteePage.goto(`${WEB_URL}/profil`);
          await expect(
            inviteePage.getByRole('heading', { name: 'Historique de mes connexions' }),
          ).toBeVisible();
          await inviteePage.waitForTimeout(500);
          return inviteePage.locator('body').innerText();
        },
        { timeout: 30_000, intervals: [500, 1_000, 2_000] },
      )
      .toContain('Connexion réussie');
    await expect(inviteePage.locator('body')).toContainText('Camille');
    await expect(
      inviteePage.getByRole('table', { name: 'Historique de mes connexions' }),
    ).toBeVisible();
  });

  await test.step('La Personne corrige sa date de naissance depuis Mon profil', async () => {
    await inviteePage.getByRole('button', { name: 'Modifier mes informations' }).click();
    const birthDate = inviteePage.getByLabel('Date de naissance');
    await expect(birthDate).toHaveValue('1991-06-15');
    await birthDate.fill('1991-07-20');
    await inviteePage.getByRole('button', { name: 'Enregistrer' }).click();

    await expect(inviteePage.getByRole('status')).toContainText('Profil mis à jour.');
    await expect(inviteePage.locator('body')).toContainText('20/07/1991');
  });

  await test.step('La Personne demande le changement de son adresse e-mail depuis Mon profil', async () => {
    inviteeTokenBeforeChange = await readAccessToken(inviteePage);
    await requestEmailChangeFromProfile(inviteePage, INVITEE_EMAIL, NEW_EMAIL);

    await expect(
      inviteePage.getByText(
        'Demande enregistrée : un e-mail de vérification a été envoyé à la nouvelle adresse.',
      ),
    ).toBeVisible();
    const section = emailSection(inviteePage);
    await expect(section.getByText('En attente de vérification')).toBeVisible();
    await expect(section.getByText(NEW_EMAIL)).toBeVisible();
    await expect(section.getByText(INVITEE_EMAIL)).toBeVisible();
    await expect(section.getByRole('button', { name: 'Renvoyer l’e-mail' })).toBeVisible();
    await expect(section.getByRole('button', { name: 'Annuler la demande' })).toBeVisible();

    const profile = await getJsonRecord(request, '/api/v1/me', inviteeTokenBeforeChange);
    expect(profile.email).toBe(INVITEE_EMAIL);
    expect(profile.pendingEmail).toBe(NEW_EMAIL);
    expect(typeof profile.pendingEmailExpiresAt).toBe('string');
  });

  await test.step('Le worker envoie la vérification à la nouvelle adresse et la notification à l’ancienne', async () => {
    confirmationLink = await waitForEmailChangeConfirmationLink(request, NEW_EMAIL, {
      subjectPredicate: (subject) => subject === EMAIL_CHANGE_VERIFICATION_SUBJECT,
    });
    const confirmationUrl = new URL(confirmationLink);
    expect(confirmationUrl.origin).toBe(WEB_URL);
    expect(confirmationUrl.pathname).toBe('/confirmer-email');
    expect(confirmationUrl.searchParams.get('token')).toMatch(/^[A-Za-z0-9_-]{40,}$/);

    const notification = await waitForEmail(request, INVITEE_EMAIL, {
      subjectPredicate: (subject) => subject === EMAIL_CHANGE_NOTIFICATION_SUBJECT,
    });
    expect(notification.subject).toBe(EMAIL_CHANGE_NOTIFICATION_SUBJECT);
    expect(containsEmailChangeConfirmationLink(notification)).toBe(false);
  });

  await test.step('La page publique de confirmation confirme le changement et révoque la session', async () => {
    const confirmationContext = await browser.newContext();
    const confirmationPage = await confirmationContext.newPage();
    await confirmationPage.goto(confirmationLink);
    await expect(
      confirmationPage.getByRole('heading', { name: 'Confirmation de l’adresse e-mail', level: 2 }),
    ).toBeVisible();
    await expect(confirmationPage.getByRole('status')).toContainText('Adresse e-mail confirmée');
    await expect(
      confirmationPage.getByText(
        'Votre adresse e-mail a été mise à jour. Reconnectez-vous avec votre nouvelle adresse.',
      ),
    ).toBeVisible();
    await expect(confirmationPage.getByRole('button', { name: 'Se connecter' })).toBeVisible();
    await expect(confirmationPage).toHaveURL(
      (url) => url.origin === WEB_URL && url.pathname === '/confirmer-email',
    );
    await confirmationContext.close();

    const revoked = await request.get(`${API_URL}/api/v1/me`, {
      headers: { Authorization: `Bearer ${inviteeTokenBeforeChange}` },
    });
    expect(revoked.status()).toBe(401);

    await inviteePage.goto(`${WEB_URL}/profil`);
    await expect(
      inviteePage.getByText('Votre session a expiré. Veuillez vous reconnecter.'),
    ).toBeVisible();
  });

  await test.step('La connexion réussit avec la nouvelle adresse et l’ancienne est refusée', async () => {
    await resetBrowserSession(inviteeContext, inviteePage);
    await loginWithTotp(inviteePage, NEW_EMAIL, PASSWORD, inviteeSecret);
    await expect(inviteePage.getByText('Bonjour Camille')).toBeVisible();

    await expectLoginRefused(browser, INVITEE_EMAIL, PASSWORD);
  });

  await test.step('La Personne expose la nouvelle adresse dans Mon profil et en administration, sans demande en attente', async () => {
    const newAccessToken = await readAccessToken(inviteePage);
    const profile = await getJsonRecord(request, '/api/v1/me', newAccessToken);
    expect(profile.email).toBe(NEW_EMAIL);
    expect(profile.pendingEmail).toBeNull();
    expect(profile.pendingEmailExpiresAt).toBeNull();
    personId = requireString(profile, 'personId');

    await inviteePage.goto(`${WEB_URL}/profil`);
    const section = emailSection(inviteePage);
    await expect(section.getByText(NEW_EMAIL)).toBeVisible();
    await expect(section.getByText(INVITEE_EMAIL)).toHaveCount(0);
    await expect(section.getByText('En attente de vérification')).toHaveCount(0);

    const adminToken = await readAccessToken(adminPage);
    const person = await getJsonRecord(request, `/api/v1/persons/${personId}`, adminToken);
    expect(person.email).toBe(NEW_EMAIL);

    await adminPage.locator('#language-select').selectOption('fr');
    await expect(adminPage.locator('html')).toHaveAttribute('dir', 'ltr');
    await adminPage.goto(`${WEB_URL}/personnes/${personId}`);
    await expect(adminPage.getByRole('heading', { name: 'Fiche de la Personne' })).toBeVisible();
    await expect(adminPage.locator('body')).toContainText(NEW_EMAIL);
    await expect(adminPage.locator('body')).not.toContainText(INVITEE_EMAIL);
  });

  await test.step('Le Journal d’audit expose PERSON_UPDATED avec fields=email', async () => {
    const newAccessToken = await readAccessToken(inviteePage);
    const adminToken = await readAccessToken(adminPage);
    const auditResponse = await request.get(
      `${API_URL}/api/v1/audit-log?eventType=PERSON_UPDATED&personId=${personId}&size=100`,
      { headers: { Authorization: `Bearer ${adminToken}` } },
    );
    expect(auditResponse.status()).toBe(200);
    const updatedEntries = auditItems(await auditResponse.json());
    const emailUpdate = updatedEntries.find(
      (entry) => isRecord(entry.details) && entry.details.fields === 'email',
    );
    if (emailUpdate === undefined) {
      throw new Error('Entrée d’audit PERSON_UPDATED (fields=email) introuvable');
    }
    expect(emailUpdate.actor).toBe(subjectFromAccessToken(newAccessToken));
    expect(JSON.stringify(emailUpdate.details)).not.toContain('@');

    await adminPage
      .getByRole('navigation', { name: 'Navigation principale' })
      .getByRole('link', { name: 'Journal d’audit' })
      .click();
    await expect(adminPage.getByRole('heading', { name: 'Journal d’audit' })).toBeVisible();
    await expectAuditEvent(adminPage, 'PERSON_UPDATED', 'Personne modifiée');
  });

  await test.step('En-têtes de sécurité nginx sur la réponse Web', async () => {
    const response = await request.get(`${WEB_URL}/`);
    expect(response.status()).toBe(200);
    const headers = response.headers();
    expect(headers['x-content-type-options']).toBe('nosniff');
    expect(headers['x-frame-options']).toBe('DENY');
    expect(headers['referrer-policy']).toBe('strict-origin-when-cross-origin');
    expect(headers['permissions-policy']).toBe('camera=(), microphone=(), geolocation=()');
  });
});
