import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { SelectNative } from '@/components/ui/select-native';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/ui/tooltip';
import { DataTable, type DataTableColumn } from '@/components/patterns/data-table';
import { EmptyState } from '@/components/patterns/empty-state';
import { ErrorPanel } from '@/components/patterns/error-panel';
import { FilterBar } from '@/components/patterns/filter-bar';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { PageHeader } from '@/components/patterns/page-header';
import { InfoIcon, ScrollTextIcon } from 'lucide-react';
import { useEffect, useState, type SubmitEvent } from 'react';
import {
  AUDIT_EVENT_TYPES,
  DEFAULT_AUDIT_PAGE_SIZE,
  type AuditApi,
  type AuditEntry,
  type AuditEntryPage,
  type AuditEventType,
  type AuditSearchParams,
} from '../api/audit';
import { auditErrorKey, classifyAuditError, type AuditErrorReason } from '../audit/errors';
import { auditEventLabel } from '../audit/labels';
import { auditPeriodToInstants, type AuditPeriodInstants } from '../audit/period';
import { formatDateTime, formatPersonName } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';

const SPECIAL_ACTORS = new Set(['system', 'anonymous', 'keycloak']);

interface AuditFilterValues {
  fromDate: string;
  toDate: string;
  eventType: '' | AuditEventType;
  search: string;
}

interface AuditFilterErrors {
  period?: TranslationKey;
}

const EMPTY_FILTERS: AuditFilterValues = {
  fromDate: '',
  toDate: '',
  eventType: '',
  search: '',
};

type AuditState =
  | { status: 'loading' }
  | { status: 'ready'; page: AuditEntryPage }
  | { status: 'error'; reason: AuditErrorReason };

interface AuditLogPageProps {
  auditApi: AuditApi;
  accessToken: string;
}

function validateFilters(filters: AuditFilterValues): AuditFilterErrors {
  const errors: AuditFilterErrors = {};
  if (
    filters.fromDate.length > 0 &&
    filters.toDate.length > 0 &&
    filters.fromDate > filters.toDate
  ) {
    errors.period = 'audit.error.invalidPeriod';
  }
  return errors;
}

function buildSearchParams(
  filters: AuditFilterValues,
  page: number,
  instants: AuditPeriodInstants,
): AuditSearchParams {
  const params: AuditSearchParams = { page, size: DEFAULT_AUDIT_PAGE_SIZE };
  if (instants.from !== undefined) {
    params.from = instants.from;
  }
  if (instants.to !== undefined) {
    params.to = instants.to;
  }
  if (filters.eventType !== '') {
    params.eventType = filters.eventType;
  }
  const search = filters.search.trim();
  if (search.length > 0) {
    params.search = search;
  }
  return params;
}

interface FilterFormProps {
  values: AuditFilterValues;
  errors: AuditFilterErrors;
  onChange: (next: Partial<AuditFilterValues>) => void;
  onSubmit: (event: SubmitEvent<HTMLFormElement>) => void;
  onReset: () => void;
}

function FilterForm({ values, errors, onChange, onSubmit, onReset }: FilterFormProps) {
  const { t } = useI18n();
  return (
    <FilterBar
      label={t('audit.filtersLabel')}
      className="lg:grid-cols-[9.5rem_9.5rem_minmax(12rem,1fr)_minmax(12rem,1fr)]"
      onSubmit={onSubmit}
      actions={
        <>
          <Button type="submit">{t('audit.applyFilters')}</Button>
          <Button type="button" variant="secondary" onClick={onReset}>
            {t('audit.resetFilters')}
          </Button>
        </>
      }
    >
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="audit-from">{t('audit.filterFrom')}</Label>
        <Input
          id="audit-from"
          name="from"
          type="date"
          value={values.fromDate}
          aria-invalid={errors.period !== undefined ? true : undefined}
          aria-describedby={errors.period !== undefined ? 'audit-period-error' : undefined}
          onChange={(event) => {
            onChange({ fromDate: event.target.value });
          }}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="audit-to">{t('audit.filterTo')}</Label>
        <Input
          id="audit-to"
          name="to"
          type="date"
          value={values.toDate}
          aria-invalid={errors.period !== undefined ? true : undefined}
          aria-describedby={errors.period !== undefined ? 'audit-period-error' : undefined}
          onChange={(event) => {
            onChange({ toDate: event.target.value });
          }}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="audit-event-type">{t('audit.filterEventType')}</Label>
        <SelectNative
          id="audit-event-type"
          name="eventType"
          value={values.eventType}
          onChange={(event) => {
            onChange({ eventType: event.target.value as '' | AuditEventType });
          }}
        >
          <option value="">{t('audit.filterAllEventTypes')}</option>
          {AUDIT_EVENT_TYPES.map((eventType) => (
            <option key={eventType} value={eventType}>
              {auditEventLabel(t, eventType)}
            </option>
          ))}
        </SelectNative>
      </div>
      <div className="flex flex-col gap-1.5">
        <div className="flex items-center gap-1">
          <Label htmlFor="audit-person">{t('audit.filterPerson')}</Label>
          <TooltipProvider delayDuration={0}>
            <Tooltip>
              <TooltipTrigger asChild>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  className="-my-0.5 size-4 min-h-0 rounded-full p-0 text-muted-foreground hover:text-foreground"
                  aria-label={t('audit.filterPersonHelpLabel')}
                >
                  <InfoIcon className="size-4" aria-hidden="true" />
                </Button>
              </TooltipTrigger>
              <TooltipContent className="max-w-56 text-xs leading-relaxed">
                {t('audit.filterPersonHint')}
              </TooltipContent>
            </Tooltip>
          </TooltipProvider>
        </div>
        <Input
          id="audit-person"
          name="search"
          type="text"
          value={values.search}
          placeholder={t('audit.filterPersonPlaceholder')}
          onChange={(event) => {
            onChange({ search: event.target.value });
          }}
        />
      </div>
      {errors.period !== undefined && (
        <Alert variant="danger" id="audit-period-error" className="col-span-full">
          <AlertDescription>{t(errors.period)}</AlertDescription>
        </Alert>
      )}
    </FilterBar>
  );
}

interface AuditTableProps {
  page: AuditEntryPage;
  onPrevious: () => void;
  onNext: () => void;
}

function auditActorLabel(entry: AuditEntry, unknownLabel: string): string {
  const fullName = formatPersonName(entry.actorFirstName, entry.actorLastName);
  if (fullName !== null) {
    return fullName;
  }
  return SPECIAL_ACTORS.has(entry.actor) ? entry.actor : unknownLabel;
}

function auditTargetLabel(
  entry: AuditEntry,
  notProvidedLabel: string,
  unknownLabel: string,
): string {
  if (entry.personPseudonym === null) {
    return notProvidedLabel;
  }
  return formatPersonName(entry.personFirstName, entry.personLastName) ?? unknownLabel;
}

function AuditTable({ page, onPrevious, onNext }: AuditTableProps) {
  const { t } = useI18n();
  if (page.items.length === 0) {
    return <EmptyState icon={<ScrollTextIcon />} title={t('audit.empty')} />;
  }

  const columns: readonly DataTableColumn<AuditEntry>[] = [
    {
      key: 'date',
      header: t('audit.columnDate'),
      cell: (entry) => (
        <bdi className="whitespace-nowrap tabular-nums">{formatDateTime(entry.occurredAt)}</bdi>
      ),
    },
    {
      key: 'actor',
      header: t('audit.columnActor'),
      cell: (entry) => <bdi>{auditActorLabel(entry, t('audit.unknownActor'))}</bdi>,
    },
    {
      key: 'eventType',
      header: t('audit.columnEventType'),
      cell: (entry) => auditEventLabel(t, entry.eventType),
    },
    {
      key: 'target',
      header: t('audit.columnTarget'),
      cell: (entry) => (
        <bdi>{auditTargetLabel(entry, t('audit.notProvided'), t('audit.unknownTarget'))}</bdi>
      ),
    },
  ];

  return (
    <div className="space-y-4">
      <DataTable
        caption={t('audit.tableCaption')}
        columns={columns}
        rows={page.items}
        getRowKey={(entry) => entry.id}
      />
      <nav
        className="flex flex-wrap items-center justify-between gap-3"
        aria-label={t('audit.paginationLabel')}
      >
        <Button type="button" variant="secondary" onClick={onPrevious} disabled={page.page <= 0}>
          {t('audit.paginationPrevious')}
        </Button>
        <p className="m-0 text-sm font-semibold text-muted-foreground tabular-nums">
          <bdi>
            {t('audit.paginationStatus', {
              page: page.page + 1,
              totalPages: page.totalPages,
              total: page.totalElements,
            })}
          </bdi>
        </p>
        <Button
          type="button"
          variant="secondary"
          onClick={onNext}
          disabled={page.page >= page.totalPages - 1}
        >
          {t('audit.paginationNext')}
        </Button>
      </nav>
    </div>
  );
}

export function AuditLogPage({ auditApi, accessToken }: AuditLogPageProps) {
  const { t } = useI18n();
  const [filters, setFilters] = useState<AuditFilterValues>(EMPTY_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState<AuditFilterValues>(EMPTY_FILTERS);
  const [errors, setErrors] = useState<AuditFilterErrors>({});
  const [page, setPage] = useState(0);
  const [attempt, setAttempt] = useState(0);
  const [state, setState] = useState<AuditState>({ status: 'loading' });

  useEffect(() => {
    let cancelled = false;

    async function load() {
      try {
        const instants = auditPeriodToInstants({
          fromDate: appliedFilters.fromDate,
          toDate: appliedFilters.toDate,
        });
        const result = await auditApi.listAuditEntries(
          accessToken,
          buildSearchParams(appliedFilters, page, instants),
        );
        if (!cancelled) {
          setState({ status: 'ready', page: result });
        }
      } catch (error) {
        if (!cancelled) {
          setState({ status: 'error', reason: classifyAuditError(error) });
        }
      }
    }

    void load();
    return () => {
      cancelled = true;
    };
  }, [accessToken, appliedFilters, attempt, auditApi, page]);

  function handleFilterChange(next: Partial<AuditFilterValues>) {
    setFilters((current) => ({ ...current, ...next }));
    if (next.fromDate !== undefined || next.toDate !== undefined) {
      setErrors((current) => ({ ...current, period: undefined }));
    }
  }

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const validation = validateFilters(filters);
    if (validation.period !== undefined) {
      setErrors(validation);
      return;
    }
    setErrors({});
    setState({ status: 'loading' });
    setPage(0);
    setAppliedFilters(filters);
    setAttempt((value) => value + 1);
  }

  function handleReset() {
    setFilters(EMPTY_FILTERS);
    setAppliedFilters(EMPTY_FILTERS);
    setErrors({});
    setState({ status: 'loading' });
    setPage(0);
    setAttempt((value) => value + 1);
  }

  function handlePrevious() {
    setState({ status: 'loading' });
    setPage((value) => Math.max(0, value - 1));
  }

  function handleNext() {
    setState({ status: 'loading' });
    setPage((value) => value + 1);
  }

  function handleRetry() {
    setState({ status: 'loading' });
    setAttempt((value) => value + 1);
  }

  let content;
  if (state.status === 'loading') {
    content = <LoadingSkeleton label={t('audit.loading')} variant="table" rows={4} />;
  } else if (state.status === 'error') {
    const message = t(auditErrorKey(state.reason));
    content =
      state.reason === 'retryable' ? (
        <ErrorPanel message={message} onRetry={handleRetry} retryLabel={t('audit.retry')} />
      ) : (
        <ErrorPanel message={message} />
      );
  } else {
    content = <AuditTable page={state.page} onPrevious={handlePrevious} onNext={handleNext} />;
  }

  return (
    <div className="space-y-6">
      <PageHeader title={t('audit.title')} />
      <FilterForm
        values={filters}
        errors={errors}
        onChange={handleFilterChange}
        onSubmit={handleSubmit}
        onReset={handleReset}
      />
      {content}
    </div>
  );
}
