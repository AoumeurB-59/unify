import { expect, test } from '@playwright/test';
import {
  ADMIN_PERSON,
  DEFAULT_PERSON_ACCOUNT,
  mockApi,
  mockPersonApi,
  seedAuthenticatedSession,
} from './support/fastAuth';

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

  await navigation.getByRole('link', { name: 'Profil', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Mon profil' })).toBeVisible();
  await expect(page.getByText('camille.martin@example.test').first()).toBeVisible();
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

test('l’espace authentifié permet de demander, renvoyer puis annuler un changement d’e-mail', async ({
  page,
}) => {
  await mockApi(page);
  await seedAuthenticatedSession(page);
  await page.goto('/profil');

  const section = page.getByRole('region', { name: 'Adresse e-mail' });
  await expect(section.getByText('camille.martin@example.test')).toBeVisible();
  await section.getByRole('button', { name: 'Modifier l’e-mail' }).click();
  await section.getByLabel('Nouvelle adresse e-mail').fill('nouvelle.camille@example.test');
  await section.getByRole('button', { name: 'Enregistrer' }).click();

  await expect(
    page.getByText(
      'Demande enregistrée : un e-mail de vérification a été envoyé à la nouvelle adresse.',
    ),
  ).toBeVisible();
  await expect(section.getByText('En attente de vérification')).toBeVisible();
  await expect(section.getByText('nouvelle.camille@example.test')).toBeVisible();
  await expect(section.getByRole('button', { name: 'Annuler la demande' })).toBeVisible();

  await section.getByRole('button', { name: 'Renvoyer l’e-mail' }).click();
  await expect(
    page.getByText('E-mail de vérification renvoyé à l’adresse en attente.'),
  ).toBeVisible();

  await section.getByRole('button', { name: 'Annuler la demande' }).click();
  await expect(page.getByText('Demande de changement d’e-mail annulée.')).toBeVisible();
  await expect(section.getByText('En attente de vérification')).toHaveCount(0);
  await expect(section.getByText('camille.martin@example.test')).toBeVisible();
});

test('l’administration d’une Personne avec Compte utilisateur demande, renvoie puis annule un changement d’e-mail', async ({
  page,
}) => {
  await mockApi(page);
  await mockPersonApi(page, ADMIN_PERSON, DEFAULT_PERSON_ACCOUNT);
  await seedAuthenticatedSession(page);
  await page.goto(`/personnes/${ADMIN_PERSON.id}`);

  await expect(page.getByRole('heading', { name: 'Fiche de la Personne' })).toBeVisible();
  const section = page.getByRole('region', { name: 'Adresse e-mail' });
  await expect(section.getByText('marie.dupont@example.test').first()).toBeVisible();
  await section.getByRole('button', { name: 'Modifier l’e-mail' }).click();
  await section.getByLabel('Nouvelle adresse e-mail').fill('nouvelle.marie@example.test');
  await section.getByRole('button', { name: 'Enregistrer' }).click();

  await expect(
    page.getByText(
      'Demande enregistrée : un e-mail de vérification a été envoyé à la nouvelle adresse.',
    ),
  ).toBeVisible();
  await expect(section.getByText('En attente de vérification')).toBeVisible();
  await expect(section.getByText('nouvelle.marie@example.test').first()).toBeVisible();

  await section.getByRole('button', { name: 'Renvoyer l’e-mail' }).click();
  await expect(
    page.getByText('E-mail de vérification renvoyé à l’adresse en attente.'),
  ).toBeVisible();

  await section.getByRole('button', { name: 'Annuler la demande' }).click();
  await expect(page.getByText('Demande de changement d’e-mail annulée.')).toBeVisible();
  await expect(section.getByText('En attente de vérification')).toHaveCount(0);
  await expect(section.getByText('marie.dupont@example.test').first()).toBeVisible();
});

test('l’administration d’une Personne sans Compte utilisateur modifie directement l’e-mail', async ({
  page,
}) => {
  await mockApi(page);
  await mockPersonApi(page, ADMIN_PERSON, null);
  await seedAuthenticatedSession(page);
  await page.goto(`/personnes/${ADMIN_PERSON.id}`);

  const section = page.getByRole('region', { name: 'Adresse e-mail' });
  await section.getByRole('button', { name: 'Modifier l’e-mail' }).click();
  await section.getByLabel('Nouvelle adresse e-mail').fill('directe.marie@example.test');
  await section.getByRole('button', { name: 'Enregistrer' }).click();

  await expect(page.getByText('E-mail mis à jour.')).toBeVisible();
  await expect(section.getByText('directe.marie@example.test').first()).toBeVisible();
  await expect(section.getByText('En attente de vérification')).toHaveCount(0);
  await expect(section.getByRole('button', { name: 'Renvoyer l’e-mail' })).toHaveCount(0);
});
