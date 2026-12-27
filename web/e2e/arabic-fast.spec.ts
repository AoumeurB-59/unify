import { expect, test } from '@playwright/test';
import {
  ADMIN_PERSON,
  DEFAULT_PERSON_ACCOUNT,
  mockApi,
  mockPersonApi,
  seedAuthenticatedSession,
} from './support/fastAuth';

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

test('le changement d’e-mail est localisé en arabe RTL', async ({ page }) => {
  await mockApi(page);
  await page.addInitScript(() => {
    window.localStorage.setItem('unify.language', 'ar');
  });
  await seedAuthenticatedSession(page);
  await page.goto('/profil');

  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  const section = page.getByRole('region', { name: 'عنوان البريد الإلكتروني' });
  await section.getByRole('button', { name: 'تعديل البريد الإلكتروني' }).click();
  await section.getByLabel('عنوان البريد الإلكتروني الجديد').fill('nouvelle@example.test');
  await section.getByRole('button', { name: 'حفظ' }).click();

  await expect(page.getByText('تم تسجيل الطلب: أُرسل بريد تحقق إلى العنوان الجديد.')).toBeVisible();
  await expect(section.getByText('قيد انتظار التحقق')).toBeVisible();
  await expect(section.getByRole('button', { name: 'إلغاء الطلب' })).toBeVisible();
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
});

test('la page publique de confirmation est localisée en arabe RTL', async ({ page }) => {
  await page.route('**/api/v1/email-changes/confirm', async (route) => {
    await route.fulfill({ status: 204 });
  });
  await page.addInitScript(() => {
    window.localStorage.setItem('unify.language', 'ar');
  });

  await page.goto('/confirmer-email?token=jeton-ar');

  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await expect(page.locator('html')).toHaveAttribute('lang', 'ar');
  await expect(
    page.getByRole('heading', { name: 'تأكيد عنوان البريد الإلكتروني', level: 2 }),
  ).toBeVisible();
  await expect(page.getByText('تم تأكيد عنوان البريد الإلكتروني')).toBeVisible();
  await expect(page.getByRole('button', { name: 'تسجيل الدخول' })).toBeVisible();
});

test('la fiche Personne propose le changement d’e-mail en arabe RTL', async ({ page }) => {
  await mockApi(page);
  await mockPersonApi(page, ADMIN_PERSON, DEFAULT_PERSON_ACCOUNT);
  await page.addInitScript(() => {
    window.localStorage.setItem('unify.language', 'ar');
  });
  await seedAuthenticatedSession(page);
  await page.goto(`/personnes/${ADMIN_PERSON.id}`);

  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  const section = page.getByRole('region', { name: 'عنوان البريد الإلكتروني' });
  await section.getByRole('button', { name: 'تعديل البريد الإلكتروني' }).click();
  await section.getByLabel('عنوان البريد الإلكتروني الجديد').fill('nouvelle@example.test');
  await section.getByRole('button', { name: 'حفظ' }).click();

  await expect(page.getByText('تم تسجيل الطلب: أُرسل بريد تحقق إلى العنوان الجديد.')).toBeVisible();
  await expect(section.getByText('قيد انتظار التحقق')).toBeVisible();
  await expect(
    section.getByRole('button', { name: 'إعادة إرسال البريد الإلكتروني' }),
  ).toBeVisible();
  await expect(section.getByRole('button', { name: 'إلغاء الطلب' })).toBeVisible();
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
});
