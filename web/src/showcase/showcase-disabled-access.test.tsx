import { render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from '@/App';
import { makeAuth } from '@/test/fixtures';

vi.mock('./enabled', () => ({
  isShowcaseEnabled: () => false,
}));

beforeEach(() => {
  window.localStorage.clear();
  window.history.replaceState({}, '', '/design-system');
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
  delete document.documentElement.dataset.theme;
  document.documentElement.style.cssText = '';
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('vitrine désactivée en production standard', () => {
  it('ne révèle pas la vitrine et retombe sur le parcours applicatif', async () => {
    render(<App auth={makeAuth()} />);

    expect(
      screen.queryByRole('heading', { level: 2, name: 'Vitrine du design system' }),
    ).not.toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
  });
}, 30_000);
