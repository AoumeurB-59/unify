import { expect, test } from '@playwright/test';
import { mockKeycloak } from './support/fastAuth';

test('l’écran de connexion redirige vers l’autorisation OIDC avec PKCE S256', async ({ page }) => {
  await mockKeycloak(page);
  await page.goto('/');
  const appOrigin = new URL(page.url()).origin;

  const loginButton = page.getByRole('button', { name: 'Se connecter' });
  await expect(loginButton).toBeVisible();
  await loginButton.click();

  await page.waitForURL(
    (url) =>
      url.origin === 'http://localhost:8180' &&
      url.pathname === '/realms/unify/protocol/openid-connect/auth',
  );
  const authorizeUrl = new URL(page.url());
  expect(authorizeUrl.searchParams.get('client_id')).toBe('unify-web');
  expect(authorizeUrl.searchParams.get('response_type')).toBe('code');
  expect(authorizeUrl.searchParams.get('code_challenge_method')).toBe('S256');
  expect(authorizeUrl.searchParams.get('code_challenge') ?? '').not.toBe('');
  expect(authorizeUrl.searchParams.get('redirect_uri')).toBe(`${appOrigin}/auth/callback`);
  expect(authorizeUrl.searchParams.get('ui_locales')).toBe('fr');
  await expect(page.getByRole('heading', { name: 'Connexion Keycloak simulée' })).toBeVisible();
});
