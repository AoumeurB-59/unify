import { expect, test, type Route } from '@playwright/test';
import { mockKeycloak } from './support/fastAuth';

test('la page publique de confirmation bascule le jeton sans session puis invite à se reconnecter', async ({
  page,
}) => {
  let payload: unknown = null;
  let authorization: string | undefined;
  await page.route('**/api/v1/email-changes/confirm', async (route: Route) => {
    if (route.request().method() !== 'POST') {
      await route.fallback();
      return;
    }
    payload = route.request().postDataJSON();
    authorization = route.request().headers().authorization;
    await route.fulfill({ status: 204 });
  });
  await mockKeycloak(page);

  await page.goto('/confirmer-email?token=jeton-e2e-public');

  await expect(
    page.getByRole('heading', { name: 'Confirmation de l’adresse e-mail', level: 2 }),
  ).toBeVisible();
  await expect(page.getByRole('status')).toContainText('Adresse e-mail confirmée');
  await expect(
    page.getByText(
      'Votre adresse e-mail a été mise à jour. Reconnectez-vous avec votre nouvelle adresse.',
    ),
  ).toBeVisible();
  expect(payload).toEqual({ token: 'jeton-e2e-public' });
  expect(authorization).toBeUndefined();

  await page.getByRole('button', { name: 'Se connecter' }).click();
  await page.waitForURL(
    (url) =>
      url.origin === 'http://localhost:8180' &&
      url.pathname === '/realms/unify/protocol/openid-connect/auth',
  );
  await expect(page.getByRole('heading', { name: 'Connexion Keycloak simulée' })).toBeVisible();
});

test('la page publique de confirmation affiche une erreur localisée pour un lien invalide', async ({
  page,
}) => {
  await page.route('**/api/v1/email-changes/confirm', async (route: Route) => {
    await route.fulfill({
      status: 400,
      contentType: 'application/json',
      body: JSON.stringify({
        code: 'INVALID_EMAIL_CHANGE_TOKEN',
        message: 'Le lien de confirmation est invalide, expiré ou déjà utilisé.',
        details: [],
      }),
    });
  });

  await page.goto('/confirmer-email?token=jeton-expire');

  const alert = page.getByRole('alert');
  await expect(alert).toContainText('Confirmation impossible');
  await expect(alert).toContainText(
    'Ce lien de confirmation est invalide, expiré ou déjà utilisé.',
  );
  await expect(page.getByText('Adresse e-mail confirmée')).toHaveCount(0);
});

test('la page publique de confirmation signale une adresse indisponible ou un service indisponible', async ({
  page,
}) => {
  let status = 409;
  let code = 'PERSON_EMAIL_ALREADY_EXISTS';
  await page.route('**/api/v1/email-changes/confirm', async (route: Route) => {
    await route.fulfill({
      status,
      contentType: 'application/json',
      body: JSON.stringify({ code, message: 'Erreur simulée', details: [] }),
    });
  });

  await page.goto('/confirmer-email?token=jeton-conflit');
  await expect(page.getByRole('alert')).toContainText(
    'Cette adresse e-mail n’est plus disponible.',
  );

  status = 503;
  code = 'IDENTITY_PROVIDER_UNAVAILABLE';
  await page.reload();
  await expect(page.getByRole('alert')).toContainText(
    'Le service de confirmation est momentanément indisponible.',
  );
});

test('la page publique de confirmation signale un jeton absent sans appeler l’API', async ({
  page,
}) => {
  let called = false;
  await page.route('**/api/v1/email-changes/confirm', async (route: Route) => {
    called = true;
    await route.fulfill({ status: 204 });
  });

  await page.goto('/confirmer-email');

  await expect(page.getByRole('alert')).toContainText(
    'Le lien de confirmation est incomplet. Ouvrez le lien reçu par e-mail.',
  );
  expect(called).toBe(false);
});
