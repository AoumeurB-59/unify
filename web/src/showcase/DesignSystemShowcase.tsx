import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Avatar, AvatarFallback } from '@/components/ui/avatar';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from '@/components/ui/card';
import { Checkbox } from '@/components/ui/checkbox';
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '@/components/ui/dialog';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuShortcut,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { RadioGroup, RadioGroupItem } from '@/components/ui/radio-group';
import { SelectNative } from '@/components/ui/select-native';
import { Separator } from '@/components/ui/separator';
import {
  Sheet,
  SheetClose,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from '@/components/ui/sheet';
import { Skeleton } from '@/components/ui/skeleton';
import { toast } from '@/components/ui/sonner';
import { Switch } from '@/components/ui/switch';
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs';
import { Textarea } from '@/components/ui/textarea';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/ui/tooltip';
import { LanguageSwitcher } from '@/components/LanguageSwitcher';
import { ThemeToggle } from '@/components/ThemeToggle';
import { DataTable, type DataTableColumn } from '@/components/patterns/data-table';
import { EmptyState } from '@/components/patterns/empty-state';
import { ErrorPanel } from '@/components/patterns/error-panel';
import { FilterBar } from '@/components/patterns/filter-bar';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { PageHeader } from '@/components/patterns/page-header';
import { StatTile } from '@/components/patterns/stat-tile';
import { getActiveDesignSystem } from '@/design-system/active';
import { getFontDefinitionOrDefault } from '@/design-system/fonts';
import type { ResolvedDesignSystem, ThemeTokens } from '@/design-system/types';
import { useI18n } from '@/i18n/I18nProvider';
import { CreditCardIcon, PlusIcon, UsersIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { showcaseText, type ShowcaseText, type ShowcaseTextKey } from './showcase-text';

const FRENCH_SPECIMEN =
  'Portez ce vieux whisky au juge blond qui fume. Les chiffres 0123456789 restent tabulaires.';
const ARABIC_SPECIMEN =
  'نص تجريبي باللغة العربية لاختبار الخط والاتجاه من اليمين إلى اليسار مع الأرقام 0123456789.';
const MONO_SPECIMEN = '00000000-0000-0000-0000-000000000001 — 12/05/1990 14:30';

interface SectionProps {
  id: string;
  title: string;
  description: string;
  children: ReactNode;
}

function Section({ id, title, description, children }: SectionProps) {
  const titleId = `${id}-title`;
  return (
    <section aria-labelledby={titleId} className="space-y-4">
      <div className="space-y-1">
        <h3 id={titleId} className="m-0">
          {title}
        </h3>
        <p className="m-0 text-sm text-muted-foreground">{description}</p>
      </div>
      {children}
    </section>
  );
}

function SubSection({ id, title, children }: { id: string; title: string; children: ReactNode }) {
  const titleId = `${id}-title`;
  return (
    <section aria-labelledby={titleId} className="space-y-3">
      <h4 id={titleId} className="m-0">
        {title}
      </h4>
      {children}
    </section>
  );
}

function Group({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="space-y-2">
      <h5 className="m-0 text-sm font-semibold text-muted-foreground">{title}</h5>
      <div className="flex flex-wrap items-center gap-2">{children}</div>
    </div>
  );
}

interface TokenEntry {
  name: string;
  value: string;
}

const TOKEN_READERS: readonly { name: string; read: (tokens: ThemeTokens) => string }[] = [
  { name: 'brand.primary', read: (tokens) => tokens.brand.primary },
  { name: 'brand.secondary', read: (tokens) => tokens.brand.secondary },
  { name: 'brand.accent', read: (tokens) => tokens.brand.accent },
  { name: 'brand.onPrimary', read: (tokens) => tokens.brand.onPrimary },
  { name: 'brand.onSecondary', read: (tokens) => tokens.brand.onSecondary },
  { name: 'brand.onAccent', read: (tokens) => tokens.brand.onAccent },
  { name: 'brand.focus', read: (tokens) => tokens.brand.focus },
  { name: 'neutral.background', read: (tokens) => tokens.neutral.background },
  { name: 'neutral.surface', read: (tokens) => tokens.neutral.surface },
  { name: 'neutral.surfaceMuted', read: (tokens) => tokens.neutral.surfaceMuted },
  { name: 'neutral.text', read: (tokens) => tokens.neutral.text },
  { name: 'neutral.textMuted', read: (tokens) => tokens.neutral.textMuted },
  { name: 'neutral.border', read: (tokens) => tokens.neutral.border },
  { name: 'neutral.borderStrong', read: (tokens) => tokens.neutral.borderStrong },
  { name: 'semantic.danger', read: (tokens) => tokens.semantic.danger },
  { name: 'semantic.dangerSurface', read: (tokens) => tokens.semantic.dangerSurface },
  { name: 'semantic.success', read: (tokens) => tokens.semantic.success },
  { name: 'semantic.successSurface', read: (tokens) => tokens.semantic.successSurface },
  { name: 'semantic.warning', read: (tokens) => tokens.semantic.warning },
  { name: 'semantic.warningSurface', read: (tokens) => tokens.semantic.warningSurface },
  { name: 'semantic.info', read: (tokens) => tokens.semantic.info },
  { name: 'semantic.infoSurface', read: (tokens) => tokens.semantic.infoSurface },
];

function tokenEntries(tokens: ThemeTokens): TokenEntry[] {
  return TOKEN_READERS.map(({ name, read }) => ({ name, value: read(tokens) }));
}

function TokenSwatch({ name, value }: TokenEntry) {
  return (
    <li className="flex items-center gap-3 rounded-lg border border-border bg-card p-2">
      <span
        aria-hidden="true"
        className="size-9 shrink-0 rounded-md border border-border"
        style={{ backgroundColor: value }}
      />
      <span className="min-w-0">
        <code className="block truncate font-mono text-xs text-foreground">{name}</code>
        <span className="block font-mono text-xs text-muted-foreground">{value}</span>
      </span>
    </li>
  );
}

function PaletteCard({ title, tokens }: { title: string; tokens: ThemeTokens }) {
  return (
    <div className="space-y-2">
      <h4 className="m-0">{title}</h4>
      <ul className="grid gap-2 sm:grid-cols-2 xl:grid-cols-3">
        {tokenEntries(tokens).map((entry) => (
          <TokenSwatch key={entry.name} name={entry.name} value={entry.value} />
        ))}
      </ul>
    </div>
  );
}

function TokensSection({ text, config }: { text: ShowcaseText; config: ResolvedDesignSystem }) {
  return (
    <Section id="showcase-tokens" title={text.tokensTitle} description={text.tokensDescription}>
      <div className="grid gap-6">
        <PaletteCard title={text.lightPalette} tokens={config.light} />
        <PaletteCard title={text.darkPalette} tokens={config.dark} />
      </div>
      <div className="flex flex-wrap gap-3">
        <div className="rounded-lg border border-border bg-card px-4 py-3">
          <p className="m-0 text-xs text-muted-foreground">{text.shapeLabel}</p>
          <p className="m-0 font-mono text-sm text-foreground">
            --radius: {config.shape.radius}rem
          </p>
        </div>
      </div>
    </Section>
  );
}

function FontSampleCard({
  label,
  fontLabel,
  children,
}: {
  label: string;
  fontLabel: string;
  children: ReactNode;
}) {
  return (
    <div className="rounded-xl border border-border bg-card p-4">
      <p className="m-0 text-xs font-semibold tracking-wide text-muted-foreground uppercase">
        {label}
      </p>
      <p className="m-0 text-sm text-muted-foreground">{fontLabel}</p>
      <div className="mt-3 text-lg leading-relaxed text-foreground">{children}</div>
    </div>
  );
}

function TypographySection({ text, config }: { text: ShowcaseText; config: ResolvedDesignSystem }) {
  const { typography } = config;
  const latinFont = getFontDefinitionOrDefault(typography.latin, 'latin');
  const arabicFont = getFontDefinitionOrDefault(typography.arabic, 'arabic');
  const monoFont = getFontDefinitionOrDefault(typography.mono, 'mono');
  return (
    <Section
      id="showcase-typography"
      title={text.typographyTitle}
      description={text.typographyDescription}
    >
      <div className="grid gap-4 lg:grid-cols-3">
        <FontSampleCard label={text.latinSampleLabel} fontLabel={latinFont.label}>
          <p dir="ltr" lang="fr" className="m-0" style={{ fontFamily: 'var(--font-family-latin)' }}>
            {FRENCH_SPECIMEN}
          </p>
        </FontSampleCard>
        <FontSampleCard label={text.arabicSampleLabel} fontLabel={arabicFont.label}>
          <p
            dir="rtl"
            lang="ar"
            className="m-0"
            style={{ fontFamily: 'var(--font-family-arabic)' }}
          >
            {ARABIC_SPECIMEN}
          </p>
        </FontSampleCard>
        <FontSampleCard label={text.monoSampleLabel} fontLabel={monoFont.label}>
          <p
            dir="ltr"
            lang="fr"
            className="m-0 break-all"
            style={{ fontFamily: 'var(--font-family-mono)' }}
          >
            {MONO_SPECIMEN}
          </p>
        </FontSampleCard>
      </div>
      <Group title={text.scaleLabel}>
        <div className="w-full space-y-1">
          <p className="m-0 text-3xl leading-tight font-semibold tracking-tight">
            {text.cardTitleSample}
          </p>
          <p className="m-0 text-2xl leading-tight font-semibold">{text.pageHeaderSampleTitle}</p>
          <p className="m-0 text-lg leading-snug font-semibold">{text.componentsTitle}</p>
          <p className="m-0 text-base">{text.typographyDescription}</p>
          <p className="m-0 text-sm text-muted-foreground">{text.description}</p>
        </div>
      </Group>
      <dl className="grid gap-3 rounded-xl border border-border bg-card p-4 sm:grid-cols-2 lg:grid-cols-5">
        <div>
          <dt className="text-xs text-muted-foreground">{text.latinFontLabel}</dt>
          <dd className="m-0 font-semibold">{latinFont.label}</dd>
        </div>
        <div>
          <dt className="text-xs text-muted-foreground">{text.arabicFontLabel}</dt>
          <dd className="m-0 font-semibold">{arabicFont.label}</dd>
        </div>
        <div>
          <dt className="text-xs text-muted-foreground">{text.monoFontLabel}</dt>
          <dd className="m-0 font-semibold">{monoFont.label}</dd>
        </div>
        <div>
          <dt className="text-xs text-muted-foreground">{text.baseSizeLabel}</dt>
          <dd className="m-0 font-semibold">{typography.baseSize}px</dd>
        </div>
        <div>
          <dt className="text-xs text-muted-foreground">{text.headingWeightLabel}</dt>
          <dd className="m-0 font-semibold">{typography.headingWeight}</dd>
        </div>
      </dl>
    </Section>
  );
}

const BUTTON_VARIANTS = [
  ['default', 'buttonPrimary'],
  ['secondary', 'buttonSecondary'],
  ['outline', 'buttonOutline'],
  ['ghost', 'buttonGhost'],
  ['destructive', 'buttonDestructive'],
  ['link', 'buttonLink'],
] as const satisfies readonly (readonly [string, ShowcaseTextKey])[];

const BUTTON_SIZES = [
  ['default', 'buttonSizeDefault'],
  ['sm', 'buttonSizeSm'],
  ['lg', 'buttonSizeLg'],
  ['icon', 'buttonSizeIcon'],
] as const satisfies readonly (readonly ['default' | 'sm' | 'lg' | 'icon', ShowcaseTextKey])[];

function ButtonsSection({ text }: { text: ShowcaseText }) {
  return (
    <SubSection id="showcase-buttons" title={text.buttonsTitle}>
      <Group title={text.variantsTitle}>
        {BUTTON_VARIANTS.map(([variant, key]) => (
          <Button key={variant} variant={variant}>
            {text[key]}
          </Button>
        ))}
      </Group>
      <Group title={text.sizesTitle}>
        {BUTTON_SIZES.map(([size, key]) =>
          size === 'icon' ? (
            <Button key={size} size={size} aria-label={text[key]}>
              <PlusIcon aria-hidden="true" />
            </Button>
          ) : (
            <Button key={size} size={size}>
              {text[key]}
            </Button>
          ),
        )}
        <Button disabled>{text.buttonDisabled}</Button>
      </Group>
    </SubSection>
  );
}

const BADGE_VARIANTS = [
  ['neutral', 'badgeNeutral'],
  ['primary', 'badgePrimary'],
  ['info', 'badgeInfo'],
  ['success', 'badgeSuccess'],
  ['warning', 'badgeWarning'],
  ['danger', 'badgeDanger'],
] as const satisfies readonly (readonly [string, ShowcaseTextKey])[];

function BadgesSection({ text }: { text: ShowcaseText }) {
  return (
    <SubSection id="showcase-badges" title={text.badgesTitle}>
      <Group title={text.variantsTitle}>
        {BADGE_VARIANTS.map(([variant, key]) => (
          <Badge key={variant} variant={variant}>
            {text[key]}
          </Badge>
        ))}
      </Group>
    </SubSection>
  );
}

const ALERT_VARIANTS = [
  ['info', 'alertInfo'],
  ['success', 'alertSuccess'],
  ['warning', 'alertWarning'],
  ['danger', 'alertDanger'],
] as const satisfies readonly (readonly [string, ShowcaseTextKey])[];

function AlertsSection({ text }: { text: ShowcaseText }) {
  return (
    <SubSection id="showcase-alerts" title={text.alertsTitle}>
      <div className="grid gap-3 lg:grid-cols-2">
        {ALERT_VARIANTS.map(([variant, key]) => (
          <Alert key={variant} variant={variant}>
            <AlertTitle>{text[key]}</AlertTitle>
            <AlertDescription>{text.alertMessage}</AlertDescription>
          </Alert>
        ))}
      </div>
    </SubSection>
  );
}

function FormsSection({ text }: { text: ShowcaseText }) {
  return (
    <SubSection id="showcase-forms" title={text.formsTitle}>
      <div className="grid gap-4 rounded-xl border border-border bg-card p-4 sm:grid-cols-2">
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="showcase-name">{text.nameLabel}</Label>
          <Input id="showcase-name" placeholder={text.namePlaceholder} />
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="showcase-email">{text.emailLabel}</Label>
          <Input
            id="showcase-email"
            type="email"
            defaultValue="adresse-invalide"
            aria-invalid="true"
            aria-describedby="showcase-email-error"
          />
          <p id="showcase-email-error" className="m-0 text-sm text-destructive">
            {text.emailError}
          </p>
        </div>
        <div className="flex flex-col gap-1.5 sm:col-span-2">
          <Label htmlFor="showcase-notes">{text.notesLabel}</Label>
          <Textarea id="showcase-notes" placeholder={text.notesPlaceholder} />
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="showcase-profile">{text.profileSelectLabel}</Label>
          <SelectNative id="showcase-profile" defaultValue="staff">
            <option value="admin">{text.roleAdmin}</option>
            <option value="staff">{text.roleStaff}</option>
            <option value="member">{text.roleMember}</option>
          </SelectNative>
        </div>
        <div className="flex flex-col justify-end gap-3">
          <div className="flex min-h-11 items-center gap-2">
            <Checkbox id="showcase-terms" />
            <Label htmlFor="showcase-terms">{text.checkboxLabel}</Label>
          </div>
          <div className="flex min-h-11 items-center gap-2">
            <Switch id="showcase-notifications" aria-label={text.switchLabel} defaultChecked />
            <Label htmlFor="showcase-notifications">{text.switchLabel}</Label>
          </div>
        </div>
        <fieldset className="space-y-2 sm:col-span-2">
          <legend className="text-sm font-semibold text-muted-foreground">
            {text.radioLegend}
          </legend>
          <RadioGroup
            defaultValue="light"
            aria-label={text.radioLegend}
            className="flex flex-wrap gap-4"
          >
            <div className="flex min-h-11 items-center gap-2">
              <RadioGroupItem
                value="light"
                id="showcase-radio-light"
                aria-label={text.radioLight}
              />
              <Label htmlFor="showcase-radio-light">{text.radioLight}</Label>
            </div>
            <div className="flex min-h-11 items-center gap-2">
              <RadioGroupItem value="dark" id="showcase-radio-dark" aria-label={text.radioDark} />
              <Label htmlFor="showcase-radio-dark">{text.radioDark}</Label>
            </div>
          </RadioGroup>
        </fieldset>
      </div>
    </SubSection>
  );
}

function CardsSection({ text }: { text: ShowcaseText }) {
  return (
    <SubSection id="showcase-cards" title={text.cardsTitle}>
      <Card className="max-w-md">
        <CardHeader>
          <CardTitle>{text.cardTitleSample}</CardTitle>
          <CardDescription>{text.cardDescriptionSample}</CardDescription>
        </CardHeader>
        <CardContent>
          <p className="m-0">{text.cardContentSample}</p>
        </CardContent>
        <CardFooter>
          <Button variant="secondary">{text.cardActionSample}</Button>
        </CardFooter>
      </Card>
    </SubSection>
  );
}

function DialogDemo({ text }: { text: ShowcaseText }) {
  return (
    <Group title={text.dialogGroupTitle}>
      <Dialog>
        <DialogTrigger asChild>
          <Button>{text.openDialog}</Button>
        </DialogTrigger>
        <DialogContent closeLabel={text.dialogClose}>
          <DialogHeader>
            <DialogTitle>{text.dialogTitle}</DialogTitle>
            <DialogDescription>{text.dialogDescription}</DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <DialogClose asChild>
              <Button variant="secondary">{text.dialogClose}</Button>
            </DialogClose>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </Group>
  );
}

function SheetDemo({ text }: { text: ShowcaseText }) {
  return (
    <Group title={text.sheetGroupTitle}>
      <Sheet>
        <SheetTrigger asChild>
          <Button variant="outline">{text.openSheet}</Button>
        </SheetTrigger>
        <SheetContent closeLabel={text.dialogClose}>
          <SheetHeader>
            <SheetTitle>{text.sheetTitle}</SheetTitle>
            <SheetDescription>{text.sheetDescription}</SheetDescription>
          </SheetHeader>
          <SheetFooter>
            <SheetClose asChild>
              <Button variant="secondary">{text.dialogClose}</Button>
            </SheetClose>
          </SheetFooter>
        </SheetContent>
      </Sheet>
    </Group>
  );
}

function MenuDemo({ text }: { text: ShowcaseText }) {
  return (
    <Group title={text.menuGroupTitle}>
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button variant="outline">{text.openMenu}</Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent>
          <DropdownMenuLabel>{text.menuLabel}</DropdownMenuLabel>
          <DropdownMenuItem>
            {text.menuEdit}
            <DropdownMenuShortcut>{text.menuShortcutEdit}</DropdownMenuShortcut>
          </DropdownMenuItem>
          <DropdownMenuItem>{text.menuDuplicate}</DropdownMenuItem>
          <DropdownMenuSeparator />
          <DropdownMenuItem className="text-destructive focus:text-destructive">
            {text.menuDelete}
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
    </Group>
  );
}

function TooltipDemo({ text }: { text: ShowcaseText }) {
  return (
    <Group title={text.tooltipGroupTitle}>
      <Tooltip>
        <TooltipTrigger asChild>
          <Button variant="outline">{text.tooltipTrigger}</Button>
        </TooltipTrigger>
        <TooltipContent>{text.tooltipContent}</TooltipContent>
      </Tooltip>
    </Group>
  );
}

function TabsDemo({ text }: { text: ShowcaseText }) {
  return (
    <div className="space-y-2">
      <h5 className="m-0 text-sm font-semibold text-muted-foreground">{text.tabsGroupTitle}</h5>
      <Tabs defaultValue="overview">
        <TabsList aria-label={text.tabsLabel}>
          <TabsTrigger value="overview">{text.tabOverview}</TabsTrigger>
          <TabsTrigger value="details">{text.tabDetails}</TabsTrigger>
        </TabsList>
        <TabsContent value="overview">{text.tabOverviewContent}</TabsContent>
        <TabsContent value="details">{text.tabDetailsContent}</TabsContent>
      </Tabs>
    </div>
  );
}

function OverlaysSection({ text }: { text: ShowcaseText }) {
  return (
    <SubSection id="showcase-overlays" title={text.overlaysTitle}>
      <div className="flex flex-wrap items-start gap-4">
        <DialogDemo text={text} />
        <SheetDemo text={text} />
        <MenuDemo text={text} />
        <TooltipDemo text={text} />
      </div>
      <TabsDemo text={text} />
    </SubSection>
  );
}

const TOAST_DEMOS = [
  ['toastSuccessButton', 'toastSuccessMessage', 'success'],
  ['toastErrorButton', 'toastErrorMessage', 'error'],
  ['toastInfoButton', 'toastInfoMessage', 'info'],
  ['toastWarningButton', 'toastWarningMessage', 'warning'],
  ['toastNeutralButton', 'toastNeutralMessage', 'neutral'],
] as const satisfies readonly (readonly [
  ShowcaseTextKey,
  ShowcaseTextKey,
  'success' | 'error' | 'info' | 'warning' | 'neutral',
])[];

type ToastKind = (typeof TOAST_DEMOS)[number][2];

const TOAST_EMITTERS: Record<ToastKind, (message: string) => void> = {
  success: (message) => {
    toast.success(message);
  },
  error: (message) => {
    toast.error(message);
  },
  info: (message) => {
    toast.info(message);
  },
  warning: (message) => {
    toast.warning(message);
  },
  neutral: (message) => {
    toast(message);
  },
};

function FeedbackSection({ text }: { text: ShowcaseText }) {
  return (
    <SubSection id="showcase-feedback" title={text.feedbackTitle}>
      <div className="flex flex-wrap items-center gap-4">
        <Avatar role="img" aria-label={text.avatarLabel}>
          <AvatarFallback>{text.avatarFallback}</AvatarFallback>
        </Avatar>
        <Separator orientation="vertical" className="h-8" />
        <div className="flex items-center gap-3" aria-label={text.skeletonLabel} role="group">
          <Skeleton className="size-10 rounded-full" />
          <div className="space-y-2">
            <Skeleton className="h-4 w-32" />
            <Skeleton className="h-3 w-24" />
          </div>
        </div>
      </div>
      <Group title={text.toastGroupTitle}>
        {TOAST_DEMOS.map(([buttonKey, messageKey, kind]) => (
          <Button
            key={kind}
            variant="secondary"
            onClick={() => {
              TOAST_EMITTERS[kind](text[messageKey]);
            }}
          >
            {text[buttonKey]}
          </Button>
        ))}
      </Group>
    </SubSection>
  );
}

function ComponentsSection({ text }: { text: ShowcaseText }) {
  return (
    <Section
      id="showcase-components"
      title={text.componentsTitle}
      description={text.componentsDescription}
    >
      <div className="space-y-6">
        <ButtonsSection text={text} />
        <BadgesSection text={text} />
        <AlertsSection text={text} />
        <FormsSection text={text} />
        <CardsSection text={text} />
        <OverlaysSection text={text} />
        <FeedbackSection text={text} />
      </div>
    </Section>
  );
}

interface ShowcaseRow {
  id: string;
  name: string;
  status: string;
  amount: string;
}

function PatternsSection({ text }: { text: ShowcaseText }) {
  const columns: readonly DataTableColumn<ShowcaseRow>[] = [
    { key: 'name', header: text.tableColumnName, cell: (row) => row.name },
    { key: 'status', header: text.tableColumnStatus, cell: (row) => row.status },
    {
      key: 'amount',
      header: text.tableColumnAmount,
      numeric: true,
      cell: (row) => row.amount,
    },
  ];
  const rows: readonly ShowcaseRow[] = [
    {
      id: '1',
      name: text.tableRow1Name,
      status: text.tableRow1Status,
      amount: text.tableRow1Amount,
    },
    {
      id: '2',
      name: text.tableRow2Name,
      status: text.tableRow2Status,
      amount: text.tableRow2Amount,
    },
  ];
  return (
    <Section
      id="showcase-patterns"
      title={text.patternsTitle}
      description={text.patternsDescription}
    >
      <SubSection id="showcase-pattern-page-header" title={text.pageHeaderPatternTitle}>
        <PageHeader
          title={text.pageHeaderSampleTitle}
          description={text.pageHeaderSampleDescription}
          actions={<Button>{text.pageHeaderAction}</Button>}
        />
      </SubSection>
      <SubSection id="showcase-pattern-stat-tiles" title={text.statTilesTitle}>
        <div className="grid gap-4 sm:grid-cols-2">
          <StatTile
            label={text.statPersonsLabel}
            value={text.statPersonsValue}
            hint={text.statPersonsHint}
            icon={<UsersIcon />}
          />
          <StatTile
            label={text.statMembersLabel}
            value={text.statMembersValue}
            hint={text.statMembersHint}
            icon={<CreditCardIcon />}
          />
        </div>
      </SubSection>
      <SubSection id="showcase-pattern-empty-state" title={text.emptyStatePatternTitle}>
        <EmptyState
          icon={<UsersIcon />}
          title={text.emptyStateTitle}
          description={text.emptyStateDescription}
          action={<Button>{text.emptyStateAction}</Button>}
        />
      </SubSection>
      <SubSection id="showcase-pattern-data-table" title={text.tablePatternTitle}>
        <DataTable
          caption={text.tableCaption}
          columns={columns}
          rows={rows}
          getRowKey={(row) => row.id}
        />
      </SubSection>
      <SubSection id="showcase-pattern-filter-bar" title={text.filterBarPatternTitle}>
        <FilterBar
          label={text.filterBarLabel}
          actions={
            <>
              <Button type="submit">{text.filterSubmit}</Button>
              <Button type="button" variant="secondary">
                {text.filterReset}
              </Button>
            </>
          }
          onSubmit={(event) => {
            event.preventDefault();
          }}
        >
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="showcase-filter-search">{text.filterSearchLabel}</Label>
            <Input
              id="showcase-filter-search"
              type="search"
              placeholder={text.filterSearchPlaceholder}
            />
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="showcase-filter-status">{text.filterStatusLabel}</Label>
            <SelectNative id="showcase-filter-status" defaultValue="">
              <option value="">{text.filterAllStatuses}</option>
              <option value="active">{text.filterStatusActive}</option>
              <option value="pending">{text.filterStatusPending}</option>
            </SelectNative>
          </div>
        </FilterBar>
      </SubSection>
      <SubSection id="showcase-pattern-error-panel" title={text.errorPanelPatternTitle}>
        <ErrorPanel
          title={text.errorPanelTitle}
          message={text.errorPanelMessage}
          onRetry={() => {
            toast.info(text.errorPanelRetried);
          }}
          retryLabel={text.errorPanelRetry}
        />
      </SubSection>
      <SubSection id="showcase-pattern-loading-skeletons" title={text.loadingSkeletonsTitle}>
        <div className="grid gap-4 md:grid-cols-3">
          <LoadingSkeleton label={text.skeletonListLabel} variant="list" rows={2} />
          <LoadingSkeleton label={text.skeletonTableLabel} variant="table" rows={2} />
          <LoadingSkeleton label={text.skeletonCardLabel} variant="card" rows={2} />
        </div>
      </SubSection>
    </Section>
  );
}

export default function DesignSystemShowcase() {
  const { language } = useI18n();
  const text = showcaseText(language);
  const config = getActiveDesignSystem();

  return (
    <TooltipProvider delayDuration={0}>
      <div data-slot="design-system-showcase" className="space-y-10">
        <PageHeader
          title={text.title}
          description={text.description}
          actions={
            <>
              <LanguageSwitcher />
              <ThemeToggle />
            </>
          }
        />
        <TokensSection text={text} config={config} />
        <TypographySection text={text} config={config} />
        <ComponentsSection text={text} />
        <PatternsSection text={text} />
      </div>
    </TooltipProvider>
  );
}
