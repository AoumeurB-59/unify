import { DirectionProvider } from '@radix-ui/react-direction';
import userEvent from '@testing-library/user-event';
import { render, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { Button } from './button';
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from './dialog';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuShortcut,
  DropdownMenuTrigger,
} from './dropdown-menu';
import {
  Sheet,
  SheetClose,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from './sheet';
import { Tabs, TabsContent, TabsList, TabsTrigger } from './tabs';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from './tooltip';

function DialogHarness({ showCloseButton = true }: { showCloseButton?: boolean }) {
  return (
    <Dialog>
      <DialogTrigger asChild>
        <Button>Ouvrir le dialogue</Button>
      </DialogTrigger>
      <DialogContent showCloseButton={showCloseButton} closeLabel="Fermer le dialogue">
        <DialogHeader>
          <DialogTitle>Titre du dialogue</DialogTitle>
          <DialogDescription>Description du dialogue</DialogDescription>
        </DialogHeader>
        <DialogFooter>
          <DialogClose asChild>
            <Button type="button" variant="secondary">
              Annuler
            </Button>
          </DialogClose>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

function SheetHarness({ showCloseButton = true }: { showCloseButton?: boolean }) {
  return (
    <Sheet>
      <SheetTrigger asChild>
        <Button>Ouvrir la feuille</Button>
      </SheetTrigger>
      <SheetContent side="start" showCloseButton={showCloseButton} closeLabel="Fermer la feuille">
        <SheetHeader>
          <SheetTitle>Titre de la feuille</SheetTitle>
          <SheetDescription>Description de la feuille</SheetDescription>
        </SheetHeader>
        <SheetFooter>
          <SheetClose asChild>
            <Button type="button" variant="secondary">
              Fermer
            </Button>
          </SheetClose>
        </SheetFooter>
      </SheetContent>
    </Sheet>
  );
}

describe('Dialog', () => {
  it('offre le focus piégé, Échap, la restitution du focus et le bouton de fermeture', async () => {
    const user = userEvent.setup();
    render(<DialogHarness />);
    const trigger = screen.getByRole('button', { name: 'Ouvrir le dialogue' });

    await user.click(trigger);
    const dialog = screen.getByRole('dialog', { name: 'Titre du dialogue' });
    expect(dialog).toHaveAccessibleDescription('Description du dialogue');
    expect(dialog.contains(document.activeElement)).toBe(true);

    for (let index = 0; index < 6; index += 1) {
      await user.tab();
      expect(dialog.contains(document.activeElement)).toBe(true);
    }

    const closeButton = within(dialog).getByRole('button', { name: 'Fermer le dialogue' });
    expect(closeButton).toBeInTheDocument();

    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(trigger).toHaveFocus();
  });

  it('peut masquer le bouton de fermeture', async () => {
    const user = userEvent.setup();
    render(<DialogHarness showCloseButton={false} />);
    await user.click(screen.getByRole('button', { name: 'Ouvrir le dialogue' }));
    const dialog = screen.getByRole('dialog', { name: 'Titre du dialogue' });
    expect(
      within(dialog).queryByRole('button', { name: 'Fermer le dialogue' }),
    ).not.toBeInTheDocument();
  });
}, 30_000);

describe('Sheet', () => {
  it('s’ouvre depuis le bord logique, se ferme avec Échap et restaure le focus', async () => {
    const user = userEvent.setup();
    render(<SheetHarness />);
    const trigger = screen.getByRole('button', { name: 'Ouvrir la feuille' });

    await user.click(trigger);
    const sheet = screen.getByRole('dialog', { name: 'Titre de la feuille' });
    expect(sheet).toHaveAccessibleDescription('Description de la feuille');
    expect(sheet.contains(document.activeElement)).toBe(true);
    expect(within(sheet).getByRole('button', { name: 'Fermer la feuille' })).toBeInTheDocument();

    for (let index = 0; index < 6; index += 1) {
      await user.tab();
      expect(sheet.contains(document.activeElement)).toBe(true);
    }

    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(trigger).toHaveFocus();
  });

  it('peut masquer le bouton de fermeture', async () => {
    const user = userEvent.setup();
    render(<SheetHarness showCloseButton={false} />);
    await user.click(screen.getByRole('button', { name: 'Ouvrir la feuille' }));
    const sheet = screen.getByRole('dialog', { name: 'Titre de la feuille' });
    expect(
      within(sheet).queryByRole('button', { name: 'Fermer la feuille' }),
    ).not.toBeInTheDocument();
  });
}, 30_000);

describe('DropdownMenu', () => {
  function MenuHarness({ onSelect }: { onSelect: () => void }) {
    return (
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button>Ouvrir le menu</Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent>
          <DropdownMenuLabel>Actions</DropdownMenuLabel>
          <DropdownMenuGroup>
            <DropdownMenuItem onSelect={onSelect}>
              Modifier
              <DropdownMenuShortcut>Ctrl+M</DropdownMenuShortcut>
            </DropdownMenuItem>
            <DropdownMenuSeparator />
            <DropdownMenuItem>Supprimer</DropdownMenuItem>
          </DropdownMenuGroup>
        </DropdownMenuContent>
      </DropdownMenu>
    );
  }

  it('navigue au clavier, sélectionne un élément et restitue le focus', async () => {
    const user = userEvent.setup();
    const onSelect = vi.fn<() => void>();
    render(<MenuHarness onSelect={onSelect} />);
    const trigger = screen.getByRole('button', { name: 'Ouvrir le menu' });

    await user.click(trigger);
    const menu = await screen.findByRole('menu');
    expect(within(menu).getByText('Actions')).toBeInTheDocument();
    expect(within(menu).getByRole('menuitem', { name: /Modifier/ })).toBeInTheDocument();
    expect(within(menu).getByRole('menuitem', { name: 'Supprimer' })).toBeInTheDocument();

    await user.click(within(menu).getByRole('menuitem', { name: /Modifier/ }));
    expect(onSelect).toHaveBeenCalledOnce();
    await waitFor(() => {
      expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    });
    expect(trigger).toHaveFocus();

    await user.click(trigger);
    await screen.findByRole('menu');
    await user.keyboard('{ArrowDown}');
    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    });
    expect(trigger).toHaveFocus();
  });
}, 30_000);

describe('Tooltip', () => {
  it('s’affiche au focus clavier, décrit le déclencheur et se ferme avec Échap', async () => {
    const user = userEvent.setup();
    render(
      <TooltipProvider delayDuration={0}>
        <Tooltip>
          <TooltipTrigger asChild>
            <Button>Aide</Button>
          </TooltipTrigger>
          <TooltipContent>Texte d’aide contextuelle</TooltipContent>
        </Tooltip>
      </TooltipProvider>,
    );

    await user.tab();
    expect(screen.getByRole('button', { name: 'Aide' })).toHaveFocus();
    expect(await screen.findByRole('tooltip')).toHaveTextContent('Texte d’aide contextuelle');

    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();
    });
  });
}, 30_000);

describe('Tabs', () => {
  function TabsHarness() {
    const [value, setValue] = useState('overview');
    return (
      <Tabs value={value} onValueChange={setValue}>
        <TabsList aria-label="Sections">
          <TabsTrigger value="overview">Aperçu</TabsTrigger>
          <TabsTrigger value="details">Détails</TabsTrigger>
        </TabsList>
        <TabsContent value="overview">Contenu de l’aperçu</TabsContent>
        <TabsContent value="details">Contenu des détails</TabsContent>
      </Tabs>
    );
  }

  it('sélectionne un onglet au clic et au clavier', async () => {
    const user = userEvent.setup();
    render(<TabsHarness />);

    const overview = screen.getByRole('tab', { name: 'Aperçu' });
    const details = screen.getByRole('tab', { name: 'Détails' });
    expect(overview).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('tabpanel')).toHaveTextContent('Contenu de l’aperçu');

    await user.click(details);
    expect(details).toHaveAttribute('aria-selected', 'true');
    expect(overview).toHaveAttribute('aria-selected', 'false');
    expect(screen.getByRole('tabpanel')).toHaveTextContent('Contenu des détails');

    details.focus();
    await user.keyboard('{ArrowLeft}');
    expect(overview).toHaveFocus();
    expect(overview).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('tabpanel')).toHaveTextContent('Contenu de l’aperçu');
  });

  it('inverse la navigation clavier des onglets dans un contexte RTL', async () => {
    const user = userEvent.setup();
    render(
      <DirectionProvider dir="rtl">
        <TabsHarness />
      </DirectionProvider>,
    );

    const overview = screen.getByRole('tab', { name: 'Aperçu' });
    const details = screen.getByRole('tab', { name: 'Détails' });
    overview.focus();
    await user.keyboard('{ArrowLeft}');
    expect(details).toHaveFocus();
    expect(details).toHaveAttribute('aria-selected', 'true');

    await user.keyboard('{ArrowRight}');
    expect(overview).toHaveFocus();
    expect(overview).toHaveAttribute('aria-selected', 'true');
  });
}, 30_000);
