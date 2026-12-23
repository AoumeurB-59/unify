import { expect, test } from '@playwright/test';
import { mockApi, seedAuthenticatedSession } from './support/fastAuth';

test('espace authentifié avec API interceptée : tableau de bord puis profil', async ({ page }) => {
  await mockApi(page);
  await seedAuthenticatedSession(page);
  await page.goto('/');

  await expect(page.getByRole('heading', { name: 'Tableau de bord', level: 2 })).toBeVisible();
  await expect(page.getByText('Bonjour Camille')).toBeVisible();
  await expect(page.getByText('Administrateur').first()).toBeVisible();
  const navigation = page.getByRole('navigation', { name: 'Navigation principale' });
  await expect(navigation.getByRole('link', { name: 'Personnes' })).toBeVisible();
  await expect(navigation.getByRole('link', { name: 'Journal d’audit' })).toBeVisible();

  await navigation.getByRole('link', { name: 'Profil' }).click();
  await expect(page.getByRole('heading', { name: 'Mon profil' })).toBeVisible();
  await expect(page.getByText('camille.martin@example.test')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Historique de mes connexions' })).toBeVisible();
  await expect(page.getByRole('table', { name: 'Historique de mes connexions' })).toContainText(
    'Connexion réussie',
  );
});
