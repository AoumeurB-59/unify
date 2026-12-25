import userEvent from '@testing-library/user-event';
import { render, screen, within } from '@testing-library/react';
import { UsersIcon } from 'lucide-react';
import type { SubmitEvent } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { DataTable, type DataTableColumn } from './data-table';
import { EmptyState } from './empty-state';
import { ErrorPanel } from './error-panel';
import { FilterBar } from './filter-bar';
import { LoadingSkeleton } from './loading-skeleton';
import { PageHeader } from './page-header';
import { StatTile } from './stat-tile';

interface SampleRow {
  id: string;
  name: string;
  amount: number;
}

const SAMPLE_COLUMNS: readonly DataTableColumn<SampleRow>[] = [
  { key: 'name', header: 'Nom', cell: (row) => row.name },
  { key: 'amount', header: 'Montant', numeric: true, cell: (row) => `${String(row.amount)} €` },
];

const SAMPLE_ROWS: readonly SampleRow[] = [
  { id: '1', name: 'Cotisation annuelle', amount: 120 },
  { id: '2', name: 'Atelier calligraphie', amount: 45 },
];

describe('motifs transverses', () => {
  it('rend un en-tête de page complet et une version minimale', () => {
    const { rerender } = render(
      <PageHeader
        title="Personnes"
        description="Liste des Personnes enregistrées."
        actions={<Button>Créer</Button>}
      />,
    );

    expect(screen.getByRole('heading', { level: 2, name: 'Personnes' })).toBeInTheDocument();
    expect(screen.getByText('Liste des Personnes enregistrées.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Créer' })).toBeInTheDocument();

    rerender(<PageHeader title="Titre seul" />);
    expect(screen.getByRole('heading', { level: 2, name: 'Titre seul' })).toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('rend une tuile statistique avec libellé, valeur, précision et icône décorative', () => {
    const { rerender } = render(
      <StatTile label="Personnes" value="1 250" hint="12 nouvelles ce mois" icon={<UsersIcon />} />,
    );
    expect(screen.getByText('Personnes')).toBeInTheDocument();
    expect(screen.getByText('1 250')).toBeInTheDocument();
    expect(screen.getByText('12 nouvelles ce mois')).toBeInTheDocument();

    const iconWrapper = screen
      .getByText('Personnes')
      .closest('[data-slot="stat-tile"]')
      ?.querySelector('[aria-hidden="true"]');
    expect(iconWrapper).not.toBeNull();

    rerender(<StatTile label="Adhésions" value="860" />);
    expect(screen.getByText('Adhésions')).toBeInTheDocument();
    expect(screen.getByText('860')).toBeInTheDocument();
  });

  it('rend un état vide avec titre, explication et action facultative', () => {
    const { rerender } = render(
      <EmptyState
        icon={<UsersIcon />}
        title="Aucune Personne"
        description="Créez une première Personne pour commencer."
        action={<Button>Créer une Personne</Button>}
      />,
    );
    expect(screen.getByText('Aucune Personne')).toBeInTheDocument();
    expect(screen.getByText('Créez une première Personne pour commencer.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Créer une Personne' })).toBeInTheDocument();

    rerender(<EmptyState title="Rien à afficher" />);
    expect(screen.getByText('Rien à afficher')).toBeInTheDocument();
  });

  it('rend un tableau de données générique avec légende, en-têtes et cellules numériques', () => {
    render(
      <DataTable
        caption="Mouvements financiers"
        columns={SAMPLE_COLUMNS}
        rows={SAMPLE_ROWS}
        getRowKey={(row) => row.id}
      />,
    );

    const table = screen.getByRole('table', { name: 'Mouvements financiers' });
    expect(within(table).getByRole('columnheader', { name: 'Nom' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Montant' })).toBeInTheDocument();
    expect(within(table).getByText('Cotisation annuelle')).toBeInTheDocument();
    expect(within(table).getByText('120 €')).toBeInTheDocument();
    expect(within(table).getAllByRole('row')).toHaveLength(3);
  });

  it('rend une barre de filtres accessible avec champs et actions', () => {
    const onSubmit = vi.fn<(event: SubmitEvent<HTMLFormElement>) => void>((event) => {
      event.preventDefault();
    });
    const { rerender } = render(
      <FilterBar
        label="Filtres de la liste"
        actions={<Button type="submit">Filtrer</Button>}
        onSubmit={onSubmit}
      >
        <div>
          <Label htmlFor="filtre-nom">Nom</Label>
          <Input id="filtre-nom" />
        </div>
      </FilterBar>,
    );

    const search = screen.getByRole('search', { name: 'Filtres de la liste' });
    expect(within(search).getByLabelText('Nom')).toBeInTheDocument();
    expect(within(search).getByRole('button', { name: 'Filtrer' })).toBeInTheDocument();

    rerender(
      <FilterBar label="Filtres simples">
        <span>Champ unique</span>
      </FilterBar>,
    );
    expect(screen.getByRole('search', { name: 'Filtres simples' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Filtrer' })).not.toBeInTheDocument();
  });

  it('rend un panneau d’erreur rechargeable et appelle le rechargement', async () => {
    const user = userEvent.setup();
    const onRetry = vi.fn<() => void>();
    const { rerender } = render(
      <ErrorPanel
        title="Chargement impossible"
        message="La liste n’a pas pu être chargée."
        onRetry={onRetry}
        retryLabel="Réessayer"
      />,
    );

    expect(screen.getByRole('alert')).toHaveTextContent('Chargement impossible');
    expect(screen.getByRole('alert')).toHaveTextContent('La liste n’a pas pu être chargée.');
    await user.click(screen.getByRole('button', { name: 'Réessayer' }));
    expect(onRetry).toHaveBeenCalledOnce();

    rerender(<ErrorPanel message="Erreur sans titre." onRetry={onRetry} retryLabel="Réessayer" />);
    expect(screen.getByRole('alert')).toHaveTextContent('Erreur sans titre.');
    expect(screen.queryByText('Chargement impossible')).not.toBeInTheDocument();

    rerender(<ErrorPanel message="Erreur sans action de reprise." />);
    expect(screen.getByRole('alert')).toHaveTextContent('Erreur sans action de reprise.');
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('rend les squelettes de chargement dans leurs variantes avec un statut accessible', () => {
    const { rerender } = render(<LoadingSkeleton label="Chargement de la liste…" />);
    expect(screen.getByRole('status')).toHaveAccessibleName('Chargement de la liste…');
    expect(screen.getByRole('status')).toHaveAttribute('aria-busy', 'true');
    expect(document.querySelector('[data-slot="loading-skeleton-list"]')).not.toBeNull();

    rerender(<LoadingSkeleton label="Chargement du tableau…" variant="table" rows={2} />);
    expect(screen.getByRole('status')).toHaveAccessibleName('Chargement du tableau…');
    expect(document.querySelector('[data-slot="loading-skeleton-table"]')).not.toBeNull();

    rerender(<LoadingSkeleton label="Chargement des cartes…" variant="card" rows={2} />);
    expect(screen.getByRole('status')).toHaveAccessibleName('Chargement des cartes…');
    expect(document.querySelector('[data-slot="loading-skeleton-cards"]')).not.toBeNull();
  });
}, 30_000);
