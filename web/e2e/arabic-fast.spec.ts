import { expect, test } from '@playwright/test';
import { mockApi, seedAuthenticatedSession } from './support/fastAuth';

test('la bascule en arabe applique RTL et les textes arabes', async ({ page }) => {
  await mockApi(page);
  await seedAuthenticatedSession(page);
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Tableau de bord', level: 2 })).toBeVisible();

  await page.locator('#language-select').selectOption('ar');

  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await expect(page.locator('html')).toHaveAttribute('lang', 'ar');
  await expect(page.getByRole('heading', { name: 'لوحة التحكم', level: 2 })).toBeVisible();
  await expect(page.getByText('مرحبًا Camille')).toBeVisible();
  await expect(page.getByRole('link', { name: 'الأشخاص' })).toBeVisible();

  await page.locator('#language-select').selectOption('fr');
  await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
  await expect(page.getByRole('heading', { name: 'Tableau de bord', level: 2 })).toBeVisible();
});
