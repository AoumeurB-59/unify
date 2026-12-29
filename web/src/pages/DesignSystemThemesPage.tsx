import { ConfirmDialog } from '../components/ConfirmDialog';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import {
  Table,
  TableBody,
  TableCaption,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table';
import { SelectNative } from '@/components/ui/select-native';
import { Textarea } from '@/components/ui/textarea';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/ui/tooltip';
import { EmptyState } from '@/components/patterns/empty-state';
import { ErrorPanel } from '@/components/patterns/error-panel';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { PageHeader } from '@/components/patterns/page-header';
import { InfoIcon, PaletteIcon } from 'lucide-react';
import { useEffect, useId, useRef, useState, type SubmitEvent } from 'react';
import {
  DesignSystemApiError,
  parseDesignSystemFontList,
  parseDesignSystemThemeList,
  type DesignSystemApi,
  type DesignSystemFieldErrorDetail,
  type DesignSystemFont,
  type DesignSystemFontCategory,
  type DesignSystemTheme,
  type ImportDesignSystemFontInput,
  type ImportDesignSystemThemeInput,
} from '../api/designSystem';
import type { EffectivePermission } from '../api/profile';
import { setDesignSystemCatalog } from '../design-system/active';
import { parseDesignSystemCatalog } from '../design-system/catalog';
import {
  dynamicFontStack,
  getFontDefinition,
  getFontDefinitionOrDefault,
  isFontCategory,
} from '../design-system/fonts';
import { parseDesignSystemOverrideJson } from '../design-system/loader';
import { resolveDesignSystemOverride } from '../design-system/resolve';
import type { DesignSystemIssue, ResolvedDesignSystem, ThemeTokens } from '../design-system/types';
import {
  classifyDesignSystemActionError,
  classifyDesignSystemFontError,
  classifyDesignSystemImportError,
  classifyDesignSystemLoadError,
  designSystemActionErrorKey,
  designSystemFontErrorKey,
  designSystemFontFieldErrorKey,
  designSystemImportErrorKey,
  designSystemLoadErrorKey,
  type DesignSystemActionKind,
  type DesignSystemLoadErrorReason,
} from '../design-system/errors';
import { useI18n } from '../i18n/I18nProvider';
import type { Translate, TranslationKey } from '../i18n/translations';
import { hasEffectivePermission } from '../permissions/effective';

const LABEL_MAX_LENGTH = 100;
const FONT_LABEL_MAX_LENGTH = 100;
const FONT_KEY_MAX_LENGTH = 100;
const FONT_MAX_FILE_BYTES = 2 * 1024 * 1024;
const FONT_KEY_PATTERN = /^[a-z0-9][a-z0-9-]*$/;

const JSON_THEME_EXAMPLE = `{
  "schemaVersion": 1,
  "typography": { "latin": "inter", "arabic": "cairo", "baseSize": 16 },
  "shape": { "radius": 0.5 },
  "light": {
    "brand": { "primary": "#0B6E99", "onPrimary": "#FFFFFF" },
    "neutral": { "background": "#F2F7FA", "text": "#0C1F2C" }
  }
}`;

type ListState =
  | { status: 'loading' }
  | { status: 'ready'; themes: DesignSystemTheme[]; fonts: DesignSystemFont[] }
  | { status: 'error'; reason: DesignSystemLoadErrorReason };

interface ParsedJsonInput {
  status: 'empty' | 'valid' | 'invalid';
  config: Record<string, unknown> | null;
  issues: DesignSystemIssue[];
}

interface PendingAction {
  kind: DesignSystemActionKind;
  key: string;
}

interface SuccessFeedback {
  kind: 'success';
  messageKey: TranslationKey;
  params: Record<string, string>;
}

interface ErrorFeedback {
  kind: 'error';
  messageKey: TranslationKey;
}

type ThemeMutationFeedback = SuccessFeedback | ErrorFeedback;

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function parseJsonInput(text: string): ParsedJsonInput {
  if (text.trim() === '') {
    return { status: 'empty', config: null, issues: [] };
  }
  let raw: unknown;
  try {
    raw = JSON.parse(text);
  } catch {
    return {
      status: 'invalid',
      config: null,
      issues: parseDesignSystemOverrideJson(text).issues,
    };
  }
  const resolution = resolveDesignSystemOverride(raw);
  if (!isPlainObject(raw) || !resolution.accepted) {
    return { status: 'invalid', config: null, issues: resolution.issues };
  }
  return { status: 'valid', config: raw, issues: [] };
}

function labelFromFileName(fileName: string): string {
  const baseName = fileName.split(/[\\/]/).pop() ?? fileName;
  return baseName.replace(/\.[^.]+$/, '').trim();
}

async function readFileText(file: File): Promise<string> {
  if (typeof file.text === 'function') {
    return file.text();
  }
  return new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      resolve(typeof reader.result === 'string' ? reader.result : '');
    };
    reader.onerror = () => {
      reject(reader.error ?? new Error('Lecture du fichier impossible'));
    };
    reader.readAsText(file);
  });
}

function themeOrder(first: DesignSystemTheme, second: DesignSystemTheme): number {
  if (first.builtIn !== second.builtIn) {
    return first.builtIn ? -1 : 1;
  }
  const byLabel = first.label.localeCompare(second.label, undefined, { sensitivity: 'base' });
  if (byLabel !== 0) {
    return byLabel;
  }
  return first.key.localeCompare(second.key);
}

function sortThemes(themes: readonly DesignSystemTheme[]): DesignSystemTheme[] {
  return [...themes].sort(themeOrder);
}

function themesWithTheme(
  themes: readonly DesignSystemTheme[],
  theme: DesignSystemTheme,
): DesignSystemTheme[] {
  const others = themes.filter((item) => item.key !== theme.key);
  return sortThemes([...others, theme]);
}

function fontOrder(first: DesignSystemFont, second: DesignSystemFont): number {
  if (first.builtIn !== second.builtIn) {
    return first.builtIn ? -1 : 1;
  }
  const byLabel = first.label.localeCompare(second.label, undefined, { sensitivity: 'base' });
  if (byLabel !== 0) {
    return byLabel;
  }
  return first.key.localeCompare(second.key);
}

function sortFonts(fonts: readonly DesignSystemFont[]): DesignSystemFont[] {
  return [...fonts].sort(fontOrder);
}

function fontsWithFont(
  fonts: readonly DesignSystemFont[],
  font: DesignSystemFont,
): DesignSystemFont[] {
  const others = fonts.filter((item) => item.key !== font.key);
  return sortFonts([...others, font]);
}

interface PreviewVariantProps {
  label: string;
  tokens: ThemeTokens;
}

function PreviewVariant({ label, tokens }: PreviewVariantProps) {
  const { t } = useI18n();
  const swatches = [
    { name: t('designSystem.colorBackground'), value: tokens.neutral.background },
    { name: t('designSystem.colorText'), value: tokens.neutral.text },
    { name: t('designSystem.colorPrimary'), value: tokens.brand.primary },
  ];
  return (
    <div className="shrink-0 space-y-1">
      <p className="m-0 text-xs font-semibold text-muted-foreground">{label}</p>
      <div className="flex items-center gap-1.5">
        {swatches.map((swatch) => (
          <span
            key={swatch.name}
            role="img"
            aria-label={t('designSystem.swatchLabel', {
              name: swatch.name,
              value: swatch.value,
            })}
            title={t('designSystem.swatchLabel', { name: swatch.name, value: swatch.value })}
            className="size-6 rounded border border-border"
            style={{ backgroundColor: swatch.value }}
          />
        ))}
      </div>
    </div>
  );
}

function resolvedPreview(config: Record<string, unknown>): ResolvedDesignSystem | null {
  const resolution = resolveDesignSystemOverride(config);
  return resolution.accepted ? resolution.config : null;
}

function ThemePreview({ theme }: { theme: DesignSystemTheme }) {
  const { t } = useI18n();
  const config = resolvedPreview(theme.config);
  if (config === null) {
    return <p className="m-0 text-sm text-danger">{t('designSystem.invalidTheme')}</p>;
  }
  return (
    <div
      role="group"
      aria-label={t('designSystem.previewLabel', { label: theme.label })}
      className="flex flex-nowrap items-start gap-4"
    >
      <PreviewVariant label={t('designSystem.lightPreview')} tokens={config.light} />
      <PreviewVariant label={t('designSystem.darkPreview')} tokens={config.dark} />
    </div>
  );
}

interface ThemeRowActionsProps {
  theme: DesignSystemTheme;
  pendingAction: PendingAction | null;
  canUpdate: boolean;
  onSetDefault: (theme: DesignSystemTheme) => void;
  onRequestDelete: (theme: DesignSystemTheme) => void;
}

function ThemeRowActions({
  theme,
  pendingAction,
  canUpdate,
  onSetDefault,
  onRequestDelete,
}: ThemeRowActionsProps) {
  const { t } = useI18n();
  if (!canUpdate || theme.isDefault) {
    return (
      <span className="text-muted-foreground" aria-hidden="true">
        —
      </span>
    );
  }
  const pendingKind = pendingAction?.key === theme.key ? pendingAction.kind : null;
  const disabled = pendingAction !== null;
  return (
    <div className="flex flex-nowrap items-center gap-2">
      <Button
        type="button"
        variant="secondary"
        size="sm"
        disabled={disabled}
        aria-label={t('designSystem.setDefaultActionLabel', { label: theme.label })}
        onClick={() => {
          onSetDefault(theme);
        }}
      >
        {pendingKind === 'setDefault'
          ? t('designSystem.setDefaultInProgress')
          : t('designSystem.setDefaultAction')}
      </Button>
      <Button
        type="button"
        variant="destructive"
        size="sm"
        disabled={disabled}
        aria-label={t('designSystem.deleteActionLabel', { label: theme.label })}
        onClick={() => {
          onRequestDelete(theme);
        }}
      >
        {t('designSystem.deleteAction')}
      </Button>
    </div>
  );
}

interface ThemeTableProps {
  themes: readonly DesignSystemTheme[];
  pendingAction: PendingAction | null;
  canUpdate: boolean;
  onSetDefault: (theme: DesignSystemTheme) => void;
  onRequestDelete: (theme: DesignSystemTheme) => void;
}

function ThemeTable({
  themes,
  pendingAction,
  canUpdate,
  onSetDefault,
  onRequestDelete,
}: ThemeTableProps) {
  const { t } = useI18n();
  if (themes.length === 0) {
    return <EmptyState icon={<PaletteIcon />} title={t('designSystem.empty')} />;
  }
  return (
    <Table className="min-w-[54rem]">
      <TableCaption>{t('designSystem.tableCaption')}</TableCaption>
      <TableHeader>
        <TableRow>
          <TableHead scope="col">{t('designSystem.columnTheme')}</TableHead>
          <TableHead scope="col">{t('designSystem.columnKey')}</TableHead>
          <TableHead scope="col">{t('designSystem.columnPreview')}</TableHead>
          <TableHead scope="col">{t('designSystem.columnActions')}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {themes.map((theme) => (
          <TableRow key={theme.key}>
            <TableHead scope="row">
              <div className="flex flex-wrap items-center gap-2">
                <bdi className="font-semibold">{theme.label}</bdi>
                {theme.builtIn && <Badge variant="info">{t('designSystem.badgeBuiltIn')}</Badge>}
                {theme.isDefault && (
                  <Badge variant="success">{t('designSystem.badgeDefault')}</Badge>
                )}
              </div>
            </TableHead>
            <TableCell>
              <code className="whitespace-nowrap">
                <bdi>{theme.key}</bdi>
              </code>
            </TableCell>
            <TableCell>
              <ThemePreview theme={theme} />
            </TableCell>
            <TableCell>
              <ThemeRowActions
                theme={theme}
                pendingAction={pendingAction}
                canUpdate={canUpdate}
                onSetDefault={onSetDefault}
                onRequestDelete={onRequestDelete}
              />
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

interface DiagnosticsListProps {
  id?: string;
  issues: readonly DesignSystemIssue[];
}

type IssueMessageFormatter = (
  t: Translate,
  issue: DesignSystemIssue,
  params: Record<string, string | number>,
) => string;

const SIMPLE_ISSUE_KEYS: Partial<Record<DesignSystemIssue['code'], TranslationKey>> = {
  'malformed-json': 'designSystem.issue.malformedJson',
  'invalid-root': 'designSystem.issue.invalidRoot',
  'unknown-key': 'designSystem.issue.unknownKey',
  'invalid-color': 'designSystem.issue.invalidColor',
};

const EXPECTED_TYPE_KEYS: Record<string, TranslationKey> = {
  'hex-string': 'designSystem.issue.expected.hexString',
  object: 'designSystem.issue.expected.object',
  'font-key': 'designSystem.issue.expected.fontKey',
  number: 'designSystem.issue.expected.number',
};

const ISSUE_MESSAGE_FORMATTERS: Partial<Record<DesignSystemIssue['code'], IssueMessageFormatter>> =
  {
    'invalid-type': (t, issue, params) => {
      if (typeof params.expected !== 'string') {
        return issue.message;
      }
      const expectedKey = EXPECTED_TYPE_KEYS[params.expected];
      return expectedKey === undefined
        ? issue.message
        : t('designSystem.issue.invalidType', {
            key: issue.key,
            expected: t(expectedKey),
          });
    },
    'unknown-font': (t, issue, params) =>
      typeof params.value === 'string' && typeof params.known === 'string'
        ? t('designSystem.issue.unknownFont', {
            key: issue.key,
            value: params.value,
            known: params.known,
          })
        : issue.message,
    'font-category-mismatch': (t, issue, params) =>
      typeof params.value === 'string' && typeof params.category === 'string'
        ? t('designSystem.issue.fontCategoryMismatch', {
            key: issue.key,
            value: params.value,
            category: params.category,
          })
        : issue.message,
    'out-of-range': (t, issue, params) =>
      typeof params.min === 'number' && typeof params.max === 'number'
        ? t('designSystem.issue.outOfRange', {
            key: issue.key,
            min: params.min,
            max: params.max,
          })
        : issue.message,
    'unsupported-weight': (t, issue, params) =>
      typeof params.weights === 'string'
        ? t('designSystem.issue.unsupportedWeight', {
            key: issue.key,
            weights: params.weights,
          })
        : issue.message,
    'unsupported-schema-version': (t, issue, params) =>
      typeof params.value === 'number' && typeof params.expected === 'number'
        ? t('designSystem.issue.unsupportedSchemaVersion', {
            key: issue.key,
            value: params.value,
            expected: params.expected,
          })
        : issue.message,
    'insufficient-contrast': (t, issue, params) =>
      typeof params.foreground === 'string' &&
      typeof params.background === 'string' &&
      typeof issue.comparedWith === 'string' &&
      issue.ratio !== undefined &&
      issue.minimum !== undefined
        ? t('designSystem.issue.insufficientContrast', {
            key: issue.key,
            foreground: params.foreground,
            comparedWith: issue.comparedWith,
            background: params.background,
            ratio: issue.ratio.toFixed(2),
            minimum: issue.minimum,
          })
        : issue.message,
  };

function localizedIssueMessage(t: Translate, issue: DesignSystemIssue): string {
  const simpleKey = SIMPLE_ISSUE_KEYS[issue.code];
  if (simpleKey !== undefined) {
    return t(simpleKey, { key: issue.key });
  }
  const formatter = ISSUE_MESSAGE_FORMATTERS[issue.code];
  if (formatter === undefined || issue.params === undefined) {
    return issue.message;
  }
  return formatter(t, issue, issue.params);
}

function DiagnosticsList({ id, issues }: DiagnosticsListProps) {
  const { t } = useI18n();
  if (issues.length === 0) {
    return null;
  }
  return (
    <Alert id={id} variant="danger">
      <AlertTitle>{t('designSystem.diagnosticsTitle')}</AlertTitle>
      <ul className="m-0 flex list-disc flex-col gap-1.5 ps-4 text-sm">
        {issues.map((issue, index) => (
          <li key={`${issue.code}-${issue.key}-${String(index)}`}>
            <span>{localizedIssueMessage(t, issue)}</span>
            <span className="block text-xs text-muted-foreground">
              <bdi>{t('designSystem.diagnosticKey', { key: issue.key })}</bdi>
              {' — '}
              <bdi>{t('designSystem.diagnosticCode', { code: issue.code })}</bdi>
            </span>
            {issue.ratio !== undefined && issue.minimum !== undefined && (
              <span className="block text-xs text-muted-foreground">
                {t('designSystem.diagnosticContrast', {
                  ratio: issue.ratio.toFixed(2),
                  minimum: issue.minimum,
                })}
              </span>
            )}
          </li>
        ))}
      </ul>
    </Alert>
  );
}

interface ImportThemeFormProps {
  designSystemApi: DesignSystemApi;
  accessToken: string;
  onImported: (theme: DesignSystemTheme) => void;
}

interface FormFieldErrorProps {
  id?: string;
  message: TranslationKey | null;
}

function FormFieldError({ id, message }: FormFieldErrorProps) {
  const { t } = useI18n();
  if (message === null) {
    return null;
  }
  return (
    <p id={id} role="alert" className="m-0 text-sm text-danger">
      {t(message)}
    </p>
  );
}

function MutationFeedbackAlert({ feedback }: { feedback: ThemeMutationFeedback | null }) {
  const { t } = useI18n();
  if (feedback === null) {
    return null;
  }
  if (feedback.kind === 'success') {
    return (
      <Alert variant="success" role="status">
        <AlertDescription>{t(feedback.messageKey, feedback.params)}</AlertDescription>
      </Alert>
    );
  }
  return (
    <Alert variant="danger">
      <AlertDescription>{t(feedback.messageKey)}</AlertDescription>
    </Alert>
  );
}

interface ImportFeedbackProps {
  successLabel: string | null;
  apiError: TranslationKey | null;
}

function ImportFeedback({ successLabel, apiError }: ImportFeedbackProps) {
  const { t } = useI18n();
  return (
    <>
      {successLabel !== null && (
        <Alert variant="success" role="status">
          <AlertDescription>
            {t('designSystem.importSuccess', { label: successLabel })}
          </AlertDescription>
        </Alert>
      )}
      {apiError !== null && (
        <Alert variant="danger">
          <AlertDescription>{t(apiError)}</AlertDescription>
        </Alert>
      )}
    </>
  );
}

interface ImportFieldErrors {
  labelError: TranslationKey | null;
  jsonError: TranslationKey | null;
}

function validateImportForm(label: string, parsed: ParsedJsonInput): ImportFieldErrors {
  const trimmed = label.trim();
  let labelError: TranslationKey | null = null;
  if (trimmed === '') {
    labelError = 'designSystem.labelRequired';
  } else if (trimmed.length > LABEL_MAX_LENGTH) {
    labelError = 'designSystem.labelTooLong';
  }
  const jsonError: TranslationKey | null =
    parsed.status === 'empty' ? 'designSystem.jsonRequired' : null;
  return { labelError, jsonError };
}

function invalidFlag(message: TranslationKey | null): true | undefined {
  return message === null ? undefined : true;
}

function describedBy(id: string, message: TranslationKey | null): string | undefined {
  return message === null ? undefined : id;
}

function ImportThemeForm({ designSystemApi, accessToken, onImported }: ImportThemeFormProps) {
  const { t } = useI18n();
  const labelId = useId();
  const fileId = useId();
  const jsonId = useId();
  const fileInputRef = useRef<HTMLInputElement>(null);
  const [label, setLabel] = useState('');
  const [jsonText, setJsonText] = useState('');
  const [labelError, setLabelError] = useState<TranslationKey | null>(null);
  const [jsonError, setJsonError] = useState<TranslationKey | null>(null);
  const [fileError, setFileError] = useState<TranslationKey | null>(null);
  const [apiError, setApiError] = useState<TranslationKey | null>(null);
  const [successLabel, setSuccessLabel] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const parsed = parseJsonInput(jsonText);
  const diagnostics = parsed.status === 'invalid' ? parsed.issues : [];
  const diagnosticsId = `${jsonId}-diagnostics`;
  const jsonDescribedBy =
    diagnostics.length > 0 ? diagnosticsId : describedBy(`${jsonId}-error`, jsonError);

  async function handleFileChange(file: File | undefined) {
    setFileError(null);
    setApiError(null);
    setSuccessLabel(null);
    if (file === undefined) {
      return;
    }
    try {
      const text = await readFileText(file);
      setJsonText(text);
      setJsonError(null);
      if (label.trim() === '') {
        setLabel(labelFromFileName(file.name));
        setLabelError(null);
      }
    } catch {
      setFileError('designSystem.fileReadError');
    }
  }

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const { labelError: nextLabelError, jsonError: nextJsonError } = validateImportForm(
      label,
      parsed,
    );
    setLabelError(nextLabelError);
    setJsonError(nextJsonError);
    setApiError(null);
    setSuccessLabel(null);
    if (
      nextLabelError !== null ||
      nextJsonError !== null ||
      parsed.status !== 'valid' ||
      parsed.config === null
    ) {
      return;
    }
    const input: ImportDesignSystemThemeInput = {
      label: label.trim(),
      config: parsed.config,
    };
    setSubmitting(true);
    try {
      const created = await designSystemApi.importTheme(accessToken, input);
      onImported(created);
      setSuccessLabel(created.label);
      setLabel('');
      setJsonText('');
      setFileError(null);
      setLabelError(null);
      setJsonError(null);
      if (fileInputRef.current !== null) {
        fileInputRef.current.value = '';
      }
    } catch (error) {
      setApiError(designSystemImportErrorKey(classifyDesignSystemImportError(error)));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="space-y-4" aria-labelledby={`${jsonId}-title`}>
      <div className="space-y-1">
        <h3 id={`${jsonId}-title`} className="m-0 text-lg font-semibold">
          {t('designSystem.importTitle')}
        </h3>
        <p className="m-0 text-sm text-muted-foreground">{t('designSystem.importDescription')}</p>
      </div>
      <ImportFeedback successLabel={successLabel} apiError={apiError} />
      <form
        className="space-y-4"
        onSubmit={(event) => {
          void handleSubmit(event);
        }}
        noValidate
      >
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={labelId}>{t('designSystem.labelField')}</Label>
          <Input
            id={labelId}
            name="label"
            type="text"
            value={label}
            placeholder={t('designSystem.labelPlaceholder')}
            aria-invalid={invalidFlag(labelError)}
            aria-describedby={describedBy(`${labelId}-error`, labelError)}
            onChange={(event) => {
              setLabel(event.target.value);
              setLabelError(null);
            }}
          />
          <FormFieldError id={`${labelId}-error`} message={labelError} />
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={fileId}>{t('designSystem.fileField')}</Label>
          <Input
            ref={fileInputRef}
            id={fileId}
            name="themeFile"
            type="file"
            accept=".json,application/json"
            aria-invalid={invalidFlag(fileError)}
            aria-describedby={describedBy(`${fileId}-error`, fileError) ?? `${fileId}-hint`}
            className="cursor-pointer py-1 file:me-3 file:cursor-pointer file:rounded-md file:border file:border-border file:bg-secondary file:px-3 file:py-1 file:text-sm file:font-semibold file:text-secondary-foreground file:shadow-xs hover:file:bg-secondary/80"
            onChange={(event) => {
              void handleFileChange(event.target.files?.[0]);
            }}
          />
          <p id={`${fileId}-hint`} className="m-0 text-xs text-muted-foreground">
            {t('designSystem.fileHint')}
          </p>
          <FormFieldError id={`${fileId}-error`} message={fileError} />
        </div>
        <div className="flex flex-col gap-1.5">
          <div className="flex items-center gap-1">
            <Label htmlFor={jsonId}>{t('designSystem.jsonField')}</Label>
            <TooltipProvider delayDuration={0}>
              <Tooltip>
                <TooltipTrigger asChild>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="-my-0.5 size-4 min-h-0 rounded-full p-0 text-muted-foreground hover:text-foreground"
                    aria-label={t('designSystem.jsonHelpLabel')}
                  >
                    <InfoIcon className="size-4" aria-hidden="true" />
                  </Button>
                </TooltipTrigger>
                <TooltipContent className="max-w-lg text-xs leading-relaxed">
                  <p className="m-0 mb-1.5 font-semibold">{t('designSystem.jsonExampleTitle')}</p>
                  <pre
                    className="m-0 overflow-x-auto rounded-md border border-border bg-secondary p-2 text-start font-mono text-[11px] leading-snug"
                    dir="ltr"
                  >
                    <code>{JSON_THEME_EXAMPLE}</code>
                  </pre>
                  <p className="m-0 mt-1.5 text-muted-foreground">
                    {t('designSystem.jsonExampleHint')}
                  </p>
                </TooltipContent>
              </Tooltip>
            </TooltipProvider>
          </div>
          <Textarea
            id={jsonId}
            name="config"
            value={jsonText}
            rows={10}
            spellCheck={false}
            placeholder={t('designSystem.jsonPlaceholder')}
            aria-invalid={jsonError !== null || diagnostics.length > 0 || undefined}
            aria-describedby={jsonDescribedBy}
            className="font-mono text-sm"
            onChange={(event) => {
              setJsonText(event.target.value);
              setJsonError(null);
            }}
          />
          <FormFieldError id={`${jsonId}-error`} message={jsonError} />
        </div>
        <DiagnosticsList id={diagnosticsId} issues={diagnostics} />
        <div>
          <Button type="submit" disabled={submitting}>
            {submitting ? t('designSystem.importSubmitting') : t('designSystem.importSubmit')}
          </Button>
        </div>
      </form>
    </section>
  );
}

interface FontFieldErrors {
  label: TranslationKey | null;
  key: TranslationKey | null;
  category: TranslationKey | null;
  file: TranslationKey | null;
}

const EMPTY_FONT_FIELD_ERRORS: FontFieldErrors = {
  label: null,
  key: null,
  category: null,
  file: null,
};

function hasFontFieldErrors(errors: FontFieldErrors): boolean {
  return (
    errors.label !== null || errors.key !== null || errors.category !== null || errors.file !== null
  );
}

function validateFontLabelField(label: string): TranslationKey | null {
  const trimmed = label.trim();
  if (trimmed === '') {
    return 'designSystem.fontLabelRequired';
  }
  if (trimmed.length > FONT_LABEL_MAX_LENGTH) {
    return 'designSystem.fontLabelTooLong';
  }
  return null;
}

function validateFontKeyField(key: string): TranslationKey | null {
  const trimmed = key.trim();
  if (trimmed === '') {
    return 'designSystem.fontKeyRequired';
  }
  if (trimmed.length > FONT_KEY_MAX_LENGTH) {
    return 'designSystem.fontKeyTooLong';
  }
  if (!FONT_KEY_PATTERN.test(trimmed)) {
    return 'designSystem.fontKeyInvalid';
  }
  return null;
}

function validateFontCategoryField(category: DesignSystemFontCategory | ''): TranslationKey | null {
  if (category === '') {
    return 'designSystem.fontCategoryRequired';
  }
  if (!isFontCategory(category)) {
    return 'designSystem.fontCategoryInvalid';
  }
  return null;
}

function validateFontFileField(file: File | null): TranslationKey | null {
  if (file === null) {
    return 'designSystem.fontFileRequired';
  }
  if (!file.name.toLowerCase().endsWith('.woff2') || file.size === 0) {
    return 'designSystem.fontFileInvalid';
  }
  if (file.size > FONT_MAX_FILE_BYTES) {
    return 'designSystem.fontFileTooLarge';
  }
  return null;
}

function validateFontImport(values: {
  label: string;
  key: string;
  category: DesignSystemFontCategory | '';
  file: File | null;
}): FontFieldErrors {
  return {
    label: validateFontLabelField(values.label),
    key: validateFontKeyField(values.key),
    category: validateFontCategoryField(values.category),
    file: validateFontFileField(values.file),
  };
}

function mapFontServerFieldErrors(
  details: readonly DesignSystemFieldErrorDetail[],
): FontFieldErrors | null {
  const errors: FontFieldErrors = { ...EMPTY_FONT_FIELD_ERRORS };
  let mapped = false;
  for (const detail of details) {
    const messageKey = designSystemFontFieldErrorKey(detail.field, detail.code);
    if (messageKey === null) {
      continue;
    }
    if (
      detail.field === 'label' ||
      detail.field === 'key' ||
      detail.field === 'category' ||
      detail.field === 'file'
    ) {
      errors[detail.field] = messageKey;
      mapped = true;
    }
  }
  return mapped ? errors : null;
}

function fontCategoryLabelKey(category: DesignSystemFontCategory): TranslationKey {
  switch (category) {
    case 'latin':
      return 'designSystem.fontCategoryLatin';
    case 'arabic':
      return 'designSystem.fontCategoryArabic';
    case 'mono':
      return 'designSystem.fontCategoryMono';
  }
}

function fontPreviewSampleKey(category: DesignSystemFontCategory): TranslationKey {
  switch (category) {
    case 'latin':
      return 'designSystem.fontPreviewLatin';
    case 'arabic':
      return 'designSystem.fontPreviewArabic';
    case 'mono':
      return 'designSystem.fontPreviewMono';
  }
}

function fontPreviewStack(font: DesignSystemFont): string {
  const definition = getFontDefinition(font.key);
  if (definition !== undefined) {
    return definition.stack;
  }
  if (font.builtIn) {
    return getFontDefinitionOrDefault(font.key, font.category).stack;
  }
  return dynamicFontStack(font.key, font.category);
}

function FontPreview({ font }: { font: DesignSystemFont }) {
  const { t } = useI18n();
  return (
    <div role="group" aria-label={t('designSystem.fontPreviewLabel', { label: font.label })}>
      <span dir="auto" className="text-base" style={{ fontFamily: fontPreviewStack(font) }}>
        {t(fontPreviewSampleKey(font.category))}
      </span>
    </div>
  );
}

interface FontTableProps {
  fonts: readonly DesignSystemFont[];
  pendingFontKey: string | null;
  canUpdate: boolean;
  onRequestDelete: (font: DesignSystemFont) => void;
}

function FontTable({ fonts, pendingFontKey, canUpdate, onRequestDelete }: FontTableProps) {
  const { t } = useI18n();
  if (fonts.length === 0) {
    return <EmptyState icon={<PaletteIcon />} title={t('designSystem.fontsEmpty')} />;
  }
  return (
    <Table>
      <TableCaption>{t('designSystem.fontsTableCaption')}</TableCaption>
      <TableHeader>
        <TableRow>
          <TableHead scope="col">{t('designSystem.columnFont')}</TableHead>
          <TableHead scope="col">{t('designSystem.columnKey')}</TableHead>
          <TableHead scope="col">{t('designSystem.columnCategory')}</TableHead>
          <TableHead scope="col">{t('designSystem.columnPreview')}</TableHead>
          <TableHead scope="col">{t('designSystem.columnActions')}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {fonts.map((font) => (
          <TableRow key={font.key}>
            <TableHead scope="row">
              <div className="flex flex-wrap items-center gap-2">
                <bdi className="font-semibold">{font.label}</bdi>
                <Badge variant={font.builtIn ? 'info' : 'secondary'}>
                  {font.builtIn
                    ? t('designSystem.fontBadgeBuiltIn')
                    : t('designSystem.fontBadgeImported')}
                </Badge>
              </div>
            </TableHead>
            <TableCell>
              <code>
                <bdi>{font.key}</bdi>
              </code>
            </TableCell>
            <TableCell>
              <Badge variant="outline">{t(fontCategoryLabelKey(font.category))}</Badge>
            </TableCell>
            <TableCell>
              <FontPreview font={font} />
            </TableCell>
            <TableCell>
              {canUpdate && !font.builtIn && (
                <Button
                  type="button"
                  variant="destructive"
                  size="sm"
                  disabled={pendingFontKey !== null}
                  aria-label={t('designSystem.fontDeleteActionLabel', { label: font.label })}
                  onClick={() => {
                    onRequestDelete(font);
                  }}
                >
                  {t('designSystem.deleteAction')}
                </Button>
              )}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

interface FontImportFormProps {
  designSystemApi: DesignSystemApi;
  accessToken: string;
  onImported: (font: DesignSystemFont) => void;
}

function FontImportForm({ designSystemApi, accessToken, onImported }: FontImportFormProps) {
  const { t } = useI18n();
  const titleId = useId();
  const labelId = useId();
  const keyId = useId();
  const categoryId = useId();
  const fileId = useId();
  const fileInputRef = useRef<HTMLInputElement>(null);
  const [label, setLabel] = useState('');
  const [key, setKey] = useState('');
  const [category, setCategory] = useState<DesignSystemFontCategory | ''>('');
  const [file, setFile] = useState<File | null>(null);
  const [fieldErrors, setFieldErrors] = useState<FontFieldErrors>(EMPTY_FONT_FIELD_ERRORS);
  const [apiError, setApiError] = useState<TranslationKey | null>(null);
  const [successLabel, setSuccessLabel] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const keyDescribedBy = [`${keyId}-hint`, fieldErrors.key !== null ? `${keyId}-error` : null]
    .filter((item): item is string => item !== null)
    .join(' ');
  const fileDescribedBy = [`${fileId}-hint`, fieldErrors.file !== null ? `${fileId}-error` : null]
    .filter((item): item is string => item !== null)
    .join(' ');

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const nextErrors = validateFontImport({ label, key, category, file });
    setFieldErrors(nextErrors);
    setApiError(null);
    setSuccessLabel(null);
    if (
      hasFontFieldErrors(nextErrors) ||
      file === null ||
      category === '' ||
      !isFontCategory(category)
    ) {
      return;
    }
    const input: ImportDesignSystemFontInput = {
      key: key.trim(),
      label: label.trim(),
      category,
      file,
    };
    setSubmitting(true);
    try {
      const created = await designSystemApi.importFont(accessToken, input);
      onImported(created);
      setSuccessLabel(created.label);
      setLabel('');
      setKey('');
      setCategory('');
      setFile(null);
      setFieldErrors(EMPTY_FONT_FIELD_ERRORS);
      if (fileInputRef.current !== null) {
        fileInputRef.current.value = '';
      }
    } catch (error) {
      if (error instanceof DesignSystemApiError && error.status === 400) {
        const mapped = mapFontServerFieldErrors(error.details);
        if (mapped !== null) {
          setFieldErrors(mapped);
        } else {
          setApiError(designSystemFontErrorKey(classifyDesignSystemFontError(error), 'import'));
        }
      } else {
        setApiError(designSystemFontErrorKey(classifyDesignSystemFontError(error), 'import'));
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="space-y-4 border-t border-border pt-4" aria-labelledby={titleId}>
      <div className="space-y-1">
        <h3 id={titleId} className="m-0 text-lg font-semibold">
          {t('designSystem.fontImportTitle')}
        </h3>
        <p className="m-0 text-sm text-muted-foreground">
          {t('designSystem.fontImportDescription')}
        </p>
      </div>
      {successLabel !== null && (
        <Alert variant="success" role="status">
          <AlertDescription>
            {t('designSystem.fontImportSuccess', { label: successLabel })}
          </AlertDescription>
        </Alert>
      )}
      {apiError !== null && (
        <Alert variant="danger">
          <AlertDescription>{t(apiError)}</AlertDescription>
        </Alert>
      )}
      <form
        className="space-y-4"
        onSubmit={(event) => {
          void handleSubmit(event);
        }}
        noValidate
      >
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={labelId}>{t('designSystem.fontLabelField')}</Label>
          <Input
            id={labelId}
            name="fontLabel"
            type="text"
            value={label}
            placeholder={t('designSystem.fontLabelPlaceholder')}
            aria-invalid={invalidFlag(fieldErrors.label)}
            aria-describedby={describedBy(`${labelId}-error`, fieldErrors.label)}
            onChange={(event) => {
              setLabel(event.target.value);
              setFieldErrors((current) => ({ ...current, label: null }));
            }}
          />
          <FormFieldError id={`${labelId}-error`} message={fieldErrors.label} />
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={keyId}>{t('designSystem.fontKeyField')}</Label>
          <Input
            id={keyId}
            name="fontKey"
            type="text"
            value={key}
            placeholder={t('designSystem.fontKeyPlaceholder')}
            aria-invalid={invalidFlag(fieldErrors.key)}
            aria-describedby={keyDescribedBy}
            onChange={(event) => {
              setKey(event.target.value);
              setFieldErrors((current) => ({ ...current, key: null }));
            }}
          />
          <p id={`${keyId}-hint`} className="m-0 text-xs text-muted-foreground">
            {t('designSystem.fontKeyHint')}
          </p>
          <FormFieldError id={`${keyId}-error`} message={fieldErrors.key} />
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={categoryId}>{t('designSystem.fontCategoryField')}</Label>
          <SelectNative
            id={categoryId}
            name="fontCategory"
            value={category}
            aria-invalid={invalidFlag(fieldErrors.category)}
            aria-describedby={describedBy(`${categoryId}-error`, fieldErrors.category)}
            onChange={(event) => {
              const value = event.target.value;
              setCategory(isFontCategory(value) ? value : '');
              setFieldErrors((current) => ({ ...current, category: null }));
            }}
          >
            <option value="">{t('designSystem.fontCategoryPlaceholder')}</option>
            <option value="latin">{t('designSystem.fontCategoryLatin')}</option>
            <option value="arabic">{t('designSystem.fontCategoryArabic')}</option>
            <option value="mono">{t('designSystem.fontCategoryMono')}</option>
          </SelectNative>
          <FormFieldError id={`${categoryId}-error`} message={fieldErrors.category} />
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={fileId}>{t('designSystem.fontFileField')}</Label>
          <Input
            ref={fileInputRef}
            id={fileId}
            name="fontFile"
            type="file"
            accept=".woff2,font/woff2"
            aria-invalid={invalidFlag(fieldErrors.file)}
            aria-describedby={fileDescribedBy}
            className="cursor-pointer py-1 file:me-3 file:cursor-pointer file:rounded-md file:border file:border-border file:bg-secondary file:px-3 file:py-1 file:text-sm file:font-semibold file:text-secondary-foreground file:shadow-xs hover:file:bg-secondary/80"
            onChange={(event) => {
              setFile(event.target.files?.[0] ?? null);
              setFieldErrors((current) => ({ ...current, file: null }));
              setApiError(null);
              setSuccessLabel(null);
            }}
          />
          <p id={`${fileId}-hint`} className="m-0 text-xs text-muted-foreground">
            {t('designSystem.fontFileHint')}
          </p>
          <FormFieldError id={`${fileId}-error`} message={fieldErrors.file} />
        </div>
        <div>
          <Button type="submit" disabled={submitting}>
            {submitting
              ? t('designSystem.fontImportSubmitting')
              : t('designSystem.fontImportSubmit')}
          </Button>
        </div>
      </form>
    </section>
  );
}

export interface DesignSystemThemesPageProps {
  designSystemApi: DesignSystemApi;
  accessToken: string;
  effectivePermissions?: readonly EffectivePermission[];
}

export function DesignSystemThemesPage({
  designSystemApi,
  accessToken,
  effectivePermissions,
}: DesignSystemThemesPageProps) {
  const { t } = useI18n();
  const canUpdate =
    effectivePermissions === undefined ||
    hasEffectivePermission(effectivePermissions, 'identity', 'design-system', 'UPDATE');
  const [state, setState] = useState<ListState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  const [pendingAction, setPendingAction] = useState<PendingAction | null>(null);
  const [feedback, setFeedback] = useState<ThemeMutationFeedback | null>(null);
  const [themeToDelete, setThemeToDelete] = useState<DesignSystemTheme | null>(null);
  const [pendingFontDelete, setPendingFontDelete] = useState<string | null>(null);
  const [fontFeedback, setFontFeedback] = useState<ThemeMutationFeedback | null>(null);
  const [fontToDelete, setFontToDelete] = useState<DesignSystemFont | null>(null);
  const listTitleRef = useRef<HTMLHeadingElement>(null);
  const fontListTitleRef = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    let cancelled = false;

    async function load() {
      try {
        const [themes, fonts] = await Promise.all([
          designSystemApi.listThemes(accessToken),
          designSystemApi.listFonts(accessToken),
        ]);
        if (!cancelled) {
          setState({ status: 'ready', themes: sortThemes(themes), fonts: sortFonts(fonts) });
        }
      } catch (error) {
        if (!cancelled) {
          setState({ status: 'error', reason: classifyDesignSystemLoadError(error) });
        }
      }
    }

    void load();
    return () => {
      cancelled = true;
    };
  }, [accessToken, attempt, designSystemApi]);

  useEffect(() => {
    if (feedback?.kind === 'success') {
      listTitleRef.current?.focus();
    }
  }, [feedback]);

  useEffect(() => {
    if (fontFeedback?.kind === 'success') {
      fontListTitleRef.current?.focus();
    }
  }, [fontFeedback]);

  function handleRetry() {
    setFeedback(null);
    setPendingAction(null);
    setThemeToDelete(null);
    setFontFeedback(null);
    setPendingFontDelete(null);
    setFontToDelete(null);
    setState({ status: 'loading' });
    setAttempt((value) => value + 1);
  }

  async function reloadThemes(): Promise<void> {
    try {
      const themes = parseDesignSystemThemeList(await designSystemApi.listThemes(accessToken));
      setState((current) =>
        current.status === 'ready' ? { ...current, themes: sortThemes(themes) } : current,
      );
    } catch {
      // L'état optimiste local reste affiché si le rechargement échoue.
    }
  }

  async function reloadFonts(): Promise<void> {
    try {
      const fonts = parseDesignSystemFontList(await designSystemApi.listFonts(accessToken));
      setState((current) =>
        current.status === 'ready' ? { ...current, fonts: sortFonts(fonts) } : current,
      );
    } catch {
      // L'état optimiste local reste affiché si le rechargement échoue.
    }
  }

  async function refreshActiveCatalog(): Promise<void> {
    try {
      const parsed = parseDesignSystemCatalog(await designSystemApi.getCatalog());
      if (parsed.status === 'applied') {
        setDesignSystemCatalog(parsed.catalog);
      }
    } catch {
      // Le catalogue actif conserve son état précédent si le rafraîchissement échoue.
    }
  }

  async function handleActionError(error: unknown, action: DesignSystemActionKind): Promise<void> {
    const reason = classifyDesignSystemActionError(error);
    setFeedback({ kind: 'error', messageKey: designSystemActionErrorKey(reason, action) });
    if (reason === 'themeNotFound' || reason === 'themeDefault') {
      await Promise.all([reloadThemes(), refreshActiveCatalog()]);
    }
  }

  async function refreshAfterImport(created: DesignSystemTheme): Promise<void> {
    try {
      const themes = parseDesignSystemThemeList(await designSystemApi.listThemes(accessToken));
      setState((current) =>
        current.status === 'ready'
          ? { ...current, themes: themesWithTheme(themes, created) }
          : current,
      );
    } catch {
      // Le thème importé reste affiché localement si le rechargement échoue.
    }
    await refreshActiveCatalog();
  }

  function handleImported(theme: DesignSystemTheme) {
    setFeedback(null);
    setState((current) =>
      current.status === 'ready'
        ? { ...current, themes: themesWithTheme(current.themes, theme) }
        : current,
    );
    void refreshAfterImport(theme);
  }

  async function refreshAfterFontImport(created: DesignSystemFont): Promise<void> {
    try {
      const fonts = parseDesignSystemFontList(await designSystemApi.listFonts(accessToken));
      setState((current) =>
        current.status === 'ready' ? { ...current, fonts: fontsWithFont(fonts, created) } : current,
      );
    } catch {
      // La police importée reste affichée localement si le rechargement échoue.
    }
    await refreshActiveCatalog();
  }

  function handleFontImported(font: DesignSystemFont) {
    setFontFeedback(null);
    setState((current) =>
      current.status === 'ready'
        ? { ...current, fonts: fontsWithFont(current.fonts, font) }
        : current,
    );
    void refreshAfterFontImport(font);
  }

  async function handleSetDefault(theme: DesignSystemTheme) {
    setFeedback(null);
    setPendingAction({ kind: 'setDefault', key: theme.key });
    try {
      await designSystemApi.setDefaultTheme(accessToken, theme.key);
      setState((current) =>
        current.status === 'ready'
          ? {
              ...current,
              themes: current.themes.map((item) => ({
                ...item,
                isDefault: item.key === theme.key,
              })),
            }
          : current,
      );
      setFeedback({
        kind: 'success',
        messageKey: 'designSystem.setDefaultSuccess',
        params: { label: theme.label },
      });
      await Promise.all([reloadThemes(), refreshActiveCatalog()]);
    } catch (error) {
      await handleActionError(error, 'setDefault');
    } finally {
      setPendingAction(null);
    }
  }

  function handleRequestDelete(theme: DesignSystemTheme) {
    setFeedback(null);
    setThemeToDelete(theme);
  }

  function handleCancelDelete() {
    if (pendingAction?.kind === 'delete') {
      return;
    }
    setThemeToDelete(null);
  }

  async function handleConfirmDelete() {
    if (themeToDelete === null) {
      return;
    }
    const theme = themeToDelete;
    setFeedback(null);
    setPendingAction({ kind: 'delete', key: theme.key });
    try {
      await designSystemApi.deleteTheme(accessToken, theme.key);
      setState((current) =>
        current.status === 'ready'
          ? {
              ...current,
              themes: current.themes.filter((item) => item.key !== theme.key),
            }
          : current,
      );
      setThemeToDelete(null);
      setFeedback({
        kind: 'success',
        messageKey: 'designSystem.deleteSuccess',
        params: { label: theme.label },
      });
      await Promise.all([reloadThemes(), refreshActiveCatalog()]);
    } catch (error) {
      setThemeToDelete(null);
      await handleActionError(error, 'delete');
    } finally {
      setPendingAction(null);
    }
  }

  function handleRequestFontDelete(font: DesignSystemFont) {
    setFontFeedback(null);
    setFontToDelete(font);
  }

  function handleCancelFontDelete() {
    if (pendingFontDelete !== null) {
      return;
    }
    setFontToDelete(null);
  }

  async function handleConfirmFontDelete() {
    if (fontToDelete === null) {
      return;
    }
    const font = fontToDelete;
    setFontFeedback(null);
    setPendingFontDelete(font.key);
    try {
      await designSystemApi.deleteFont(accessToken, font.key);
      setState((current) =>
        current.status === 'ready'
          ? { ...current, fonts: current.fonts.filter((item) => item.key !== font.key) }
          : current,
      );
      setFontToDelete(null);
      setFontFeedback({
        kind: 'success',
        messageKey: 'designSystem.fontDeleteSuccess',
        params: { label: font.label },
      });
      await Promise.all([reloadFonts(), refreshActiveCatalog()]);
    } catch (error) {
      setFontToDelete(null);
      const reason = classifyDesignSystemFontError(error);
      setFontFeedback({
        kind: 'error',
        messageKey: designSystemFontErrorKey(reason, 'delete'),
      });
      if (reason === 'fontNotFound' || reason === 'fontBuiltIn' || reason === 'fontInUse') {
        await Promise.all([reloadFonts(), refreshActiveCatalog()]);
      }
    } finally {
      setPendingFontDelete(null);
    }
  }

  let content;
  if (state.status === 'loading') {
    content = <LoadingSkeleton label={t('designSystem.loading')} variant="table" rows={4} />;
  } else if (state.status === 'error') {
    const message = t(designSystemLoadErrorKey(state.reason));
    content =
      state.reason === 'retryable' ? (
        <ErrorPanel message={message} onRetry={handleRetry} retryLabel={t('designSystem.retry')} />
      ) : (
        <ErrorPanel message={message} />
      );
  } else {
    content = (
      <>
        <MutationFeedbackAlert feedback={feedback} />
        <section className="space-y-3" aria-labelledby="design-system-list-title">
          <h3
            id="design-system-list-title"
            ref={listTitleRef}
            tabIndex={-1}
            className="m-0 text-lg font-semibold outline-none"
          >
            {t('designSystem.listTitle')}
          </h3>
          <ThemeTable
            themes={state.themes}
            pendingAction={pendingAction}
            canUpdate={canUpdate}
            onSetDefault={(theme) => {
              void handleSetDefault(theme);
            }}
            onRequestDelete={handleRequestDelete}
          />
        </section>
        {canUpdate && (
          <ImportThemeForm
            designSystemApi={designSystemApi}
            accessToken={accessToken}
            onImported={handleImported}
          />
        )}
        <section className="space-y-3" aria-labelledby="design-system-fonts-title">
          <h3
            id="design-system-fonts-title"
            ref={fontListTitleRef}
            tabIndex={-1}
            className="m-0 text-lg font-semibold outline-none"
          >
            {t('designSystem.fontsTitle')}
          </h3>
          <MutationFeedbackAlert feedback={fontFeedback} />
          <FontTable
            fonts={state.fonts}
            pendingFontKey={pendingFontDelete}
            canUpdate={canUpdate}
            onRequestDelete={handleRequestFontDelete}
          />
          {canUpdate && (
            <FontImportForm
              designSystemApi={designSystemApi}
              accessToken={accessToken}
              onImported={handleFontImported}
            />
          )}
        </section>
        {themeToDelete !== null && (
          <ConfirmDialog
            title={t('designSystem.deleteConfirmTitle')}
            message={t('designSystem.deleteConfirmMessage', { label: themeToDelete.label })}
            confirmLabel={t('designSystem.deleteAction')}
            cancelLabel={t('designSystem.deleteCancelLabel')}
            submittingLabel={t('designSystem.deleteSubmitting')}
            submitting={pendingAction?.kind === 'delete'}
            onConfirm={() => {
              void handleConfirmDelete();
            }}
            onCancel={handleCancelDelete}
          />
        )}
        {fontToDelete !== null && (
          <ConfirmDialog
            title={t('designSystem.fontDeleteConfirmTitle')}
            message={t('designSystem.fontDeleteConfirmMessage', { label: fontToDelete.label })}
            confirmLabel={t('designSystem.deleteAction')}
            cancelLabel={t('designSystem.deleteCancelLabel')}
            submittingLabel={t('designSystem.deleteSubmitting')}
            submitting={pendingFontDelete !== null}
            onConfirm={() => {
              void handleConfirmFontDelete();
            }}
            onCancel={handleCancelFontDelete}
          />
        )}
      </>
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader title={t('designSystem.title')} description={t('designSystem.description')} />
      {content}
    </div>
  );
}
