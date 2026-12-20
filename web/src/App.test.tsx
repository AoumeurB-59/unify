import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { App } from './App';

describe('App', () => {
  it('displays the application heading', () => {
    render(<App />);

    expect(
      screen.getByRole('heading', { level: 1, name: 'Unify' }),
    ).toBeInTheDocument();
  });

  it('announces the technical foundation status', () => {
    render(<App />);

    expect(screen.getByText(/socle technique/i)).toBeInTheDocument();
  });
});
