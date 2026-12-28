import userEvent from '@testing-library/user-event';
import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { Alert, AlertDescription, AlertTitle } from './alert';
import { Avatar, AvatarFallback, AvatarImage } from './avatar';
import { Badge } from './badge';
import { Button } from './button';
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from './card';
import { Checkbox } from './checkbox';
import { Input } from './input';
import { Label } from './label';
import { RadioGroup, RadioGroupItem } from './radio-group';
import { SelectNative } from './select-native';
import { Separator } from './separator';
import { Skeleton } from './skeleton';
import { Switch } from './switch';
import { Textarea } from './textarea';

const BUTTON_VARIANTS = [
  'default',
  'secondary',
  'outline',
  'ghost',
  'destructive',
  'link',
] as const;

const BUTTON_SIZES = ['default', 'sm', 'lg', 'icon'] as const;

const BADGE_VARIANTS = [
  'neutral',
  'primary',
  'info',
  'success',
  'warning',
  'danger',
  'default',
  'secondary',
  'destructive',
  'outline',
] as const;

const ALERT_VARIANTS = ['info', 'success', 'warning', 'danger', 'default', 'destructive'] as const;

describe('Button', () => {
  it('rend chaque variante et taille et déclenche son gestionnaire de clic', async () => {
    const user = userEvent.setup();
    const onClick = vi.fn<() => void>();
    render(
      <div>
        {BUTTON_VARIANTS.map((variant) => (
          <Button key={variant} variant={variant} onClick={onClick}>
            Variante {variant}
          </Button>
        ))}
        {BUTTON_SIZES.map((size) => (
          <Button key={size} size={size} aria-label={`Taille ${size}`}>
            {size === 'icon' ? '★' : `Taille ${size}`}
          </Button>
        ))}
        <Button asChild>
          <a href="/lien-test">Lien style bouton</a>
        </Button>
        <Button disabled>Action désactivée</Button>
      </div>,
    );

    for (const variant of BUTTON_VARIANTS) {
      expect(screen.getByRole('button', { name: `Variante ${variant}` })).toHaveClass(
        'cursor-pointer',
      );
    }
    for (const size of BUTTON_SIZES) {
      expect(screen.getByRole('button', { name: `Taille ${size}` })).toBeEnabled();
    }
    expect(screen.getByRole('link', { name: 'Lien style bouton' })).toHaveAttribute(
      'href',
      '/lien-test',
    );
    expect(screen.getByRole('button', { name: 'Action désactivée' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Variante default' }));
    expect(onClick).toHaveBeenCalledOnce();
  });
}, 30_000);

describe('Badge et Alert', () => {
  it('rend les variantes de badge et d’alerte avec titres et descriptions accessibles', () => {
    render(
      <div>
        {BADGE_VARIANTS.map((variant) => (
          <Badge key={variant} variant={variant}>
            Badge {variant}
          </Badge>
        ))}
        {ALERT_VARIANTS.map((variant) => (
          <Alert key={variant} variant={variant}>
            <AlertTitle>Titre {variant}</AlertTitle>
            <AlertDescription>Description {variant}</AlertDescription>
          </Alert>
        ))}
        <Alert role="status" variant="info">
          Information discrète
        </Alert>
      </div>,
    );

    for (const variant of BADGE_VARIANTS) {
      expect(screen.getByText(`Badge ${variant}`)).toBeInTheDocument();
    }
    for (const variant of ALERT_VARIANTS) {
      expect(screen.getByText(`Titre ${variant}`)).toBeInTheDocument();
      expect(screen.getByText(`Description ${variant}`)).toBeInTheDocument();
    }
    expect(screen.getByRole('status')).toHaveTextContent('Information discrète');
  });
}, 30_000);

describe('Card et Skeleton', () => {
  it('rend les sections de carte et masque les squelettes décoratifs aux technologies d’assistance', () => {
    const { container } = render(
      <div>
        <Card aria-label="Carte de démonstration">
          <CardHeader>
            <CardTitle>Titre de carte</CardTitle>
            <CardDescription>Description de carte</CardDescription>
          </CardHeader>
          <CardContent>Contenu de carte</CardContent>
          <CardFooter>Actions de carte</CardFooter>
        </Card>
        <Skeleton className="h-4 w-32" />
      </div>,
    );

    expect(screen.getByLabelText('Carte de démonstration')).toBeInTheDocument();
    expect(screen.getByText('Titre de carte')).toBeInTheDocument();
    expect(screen.getByText('Description de carte')).toBeInTheDocument();
    expect(screen.getByText('Contenu de carte')).toBeInTheDocument();
    expect(screen.getByText('Actions de carte')).toBeInTheDocument();

    const skeleton = container.querySelector('[data-slot="skeleton"]');
    expect(skeleton).toHaveAttribute('aria-hidden', 'true');
  });
}, 30_000);

describe('champs de formulaire', () => {
  it('saisit dans les champs texte, zone de texte et sélecteur natif', async () => {
    const user = userEvent.setup();
    render(
      <div>
        <Label htmlFor="champ-nom">Nom</Label>
        <Input id="champ-nom" placeholder="Votre nom" />
        <Label htmlFor="champ-notes">Notes</Label>
        <Textarea id="champ-notes" />
        <Label htmlFor="champ-profil">Profil</Label>
        <SelectNative id="champ-profil" defaultValue="intervenant">
          <option value="administrateur">Administrateur</option>
          <option value="intervenant">Intervenant</option>
        </SelectNative>
      </div>,
    );

    const input = screen.getByLabelText('Nom');
    await user.type(input, 'Marie Dupont');
    expect(input).toHaveValue('Marie Dupont');

    const textarea = screen.getByLabelText('Notes');
    await user.type(textarea, 'Note importante');
    expect(textarea).toHaveValue('Note importante');

    const select = screen.getByLabelText('Profil');
    await user.selectOptions(select, 'administrateur');
    expect(select).toHaveValue('administrateur');
  });

  it('bascule case à cocher, interrupteur et groupe de radios', async () => {
    const user = userEvent.setup();
    render(
      <div>
        <Checkbox aria-label="Consentement" />
        <Switch aria-label="Notifications actives" defaultChecked />
        <RadioGroup aria-label="Mode d’affichage" defaultValue="clair">
          <RadioGroupItem value="clair" aria-label="Clair" id="mode-clair" />
          <Label htmlFor="mode-clair">Clair</Label>
          <RadioGroupItem value="sombre" aria-label="Sombre" id="mode-sombre" />
          <Label htmlFor="mode-sombre">Sombre</Label>
        </RadioGroup>
      </div>,
    );

    const checkbox = screen.getByRole('checkbox', { name: 'Consentement' });
    expect(checkbox).not.toBeChecked();
    await user.click(checkbox);
    expect(checkbox).toBeChecked();

    const toggle = screen.getByRole('switch', { name: 'Notifications actives' });
    expect(toggle).toHaveAttribute('aria-checked', 'true');
    await user.click(toggle);
    expect(toggle).toHaveAttribute('aria-checked', 'false');

    const group = screen.getByRole('radiogroup', { name: 'Mode d’affichage' });
    expect(group).toBeInTheDocument();
    const dark = screen.getByRole('radio', { name: 'Sombre' });
    expect(dark).toHaveAttribute('aria-checked', 'false');
    await user.click(dark);
    expect(dark).toHaveAttribute('aria-checked', 'true');
    expect(screen.getByRole('radio', { name: 'Clair' })).toHaveAttribute('aria-checked', 'false');
  });
}, 30_000);

describe('Separator et Avatar', () => {
  it('expose un séparateur sémantique et un avatar avec repli accessible', () => {
    render(
      <div>
        <Separator />
        <Separator orientation="vertical" decorative={false} />
        <Avatar aria-label="Avatar de Marie Dupont">
          <AvatarImage src="/avatar-introuvable.png" alt="" />
          <AvatarFallback>MD</AvatarFallback>
        </Avatar>
      </div>,
    );

    const separator = screen.getByRole('separator');
    expect(separator).toBeInTheDocument();
    const avatar = screen.getByLabelText('Avatar de Marie Dupont');
    expect(avatar).toBeInTheDocument();
    expect(screen.getByText('MD')).toBeInTheDocument();
  });
}, 30_000);
