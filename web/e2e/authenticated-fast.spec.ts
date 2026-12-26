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

test('l’espace authentifié permet de corriger la date de naissance', async ({ page }) => {
  await mockApi(page);
  await seedAuthenticatedSession(page);
  await page.goto('/profil');

  await expect(page.getByRole('heading', { name: 'Mon profil' })).toBeVisible();
  await page.getByRole('button', { name: 'Modifier mes informations' }).click();
  const birthDate = page.getByLabel('Date de naissance');
  await expect(birthDate).toHaveValue('1990-05-12');
  await birthDate.fill('1991-06-15');
  await page.getByRole('button', { name: 'Enregistrer' }).click();

  await expect(page.getByRole('status')).toContainText('Profil mis à jour.');
  await expect(page.getByText('15/06/1991')).toBeVisible();
});
