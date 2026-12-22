import { useEffect, useState, type SubmitEvent } from 'react';
import {
  AUDIT_EVENT_TYPES,
  DEFAULT_AUDIT_PAGE_SIZE,
  type AuditApi,
  type AuditEntryPage,
  type AuditEventType,
  type AuditSearchParams,
} from '../api/audit';
import { auditErrorKey, classifyAuditError, type AuditErrorReason } from '../audit/errors';
import { auditEventLabel } from '../audit/labels';
import { auditPeriodToInstants, type AuditPeriodInstants } from '../audit/period';
import { formatDateTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

interface AuditFilterValues {
  fromDate: string;
  toDate: string;
  eventType: '' | AuditEventType;
  personId: string;
}

interface AuditFilterErrors {
  period?: TranslationKey;
  person?: TranslationKey;
}

const EMPTY_FILTERS: AuditFilterValues = {
  fromDate: '',
  toDate: '',
  eventType: '',
  personId: '',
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
  const personId = filters.personId.trim();
  if (personId.length > 0 && !UUID_PATTERN.test(personId)) {
    errors.person = 'audit.error.invalidPerson';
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
  const personId = filters.personId.trim();
  if (personId.length > 0) {
    params.personId = personId;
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
    <form
      className="filters-form"
      role="search"
      aria-label={t('audit.filtersLabel')}
      onSubmit={onSubmit}
    >
      <div className="field">
        <label htmlFor="audit-from">{t('audit.filterFrom')}</label>
        <input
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
      <div className="field">
        <label htmlFor="audit-to">{t('audit.filterTo')}</label>
        <input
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
      <div className="field">
        <label htmlFor="audit-event-type">{t('audit.filterEventType')}</label>
        <select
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
        </select>
      </div>
      <div className="field">
        <label htmlFor="audit-person">{t('audit.filterPerson')}</label>
        <input
          id="audit-person"
          name="personId"
          type="text"
          value={values.personId}
          placeholder={t('audit.filterPersonPlaceholder')}
          aria-invalid={errors.person !== undefined ? true : undefined}
          aria-describedby={
            errors.person !== undefined
              ? 'audit-person-hint audit-person-error'
              : 'audit-person-hint'
          }
          onChange={(event) => {
            onChange({ personId: event.target.value });
          }}
        />
        <p id="audit-person-hint" className="field-hint">
          {t('audit.filterPersonHint')}
        </p>
      </div>
      <div className="form-actions filters-actions">
        <button type="submit" className="button">
          {t('audit.applyFilters')}
        </button>
        <button type="button" className="button button-secondary" onClick={onReset}>
          {t('audit.resetFilters')}
        </button>
      </div>
      {errors.period !== undefined && (
        <p id="audit-period-error" className="field-error filters-error" role="alert">
          {t(errors.period)}
        </p>
      )}
      {errors.person !== undefined && (
        <p id="audit-person-error" className="field-error filters-error" role="alert">
          {t(errors.person)}
        </p>
      )}
    </form>
  );
}

interface AuditTableProps {
  page: AuditEntryPage;
  onPrevious: () => void;
  onNext: () => void;
}

function AuditTable({ page, onPrevious, onNext }: AuditTableProps) {
  const { t } = useI18n();
  if (page.items.length === 0) {
    return <p className="muted">{t('audit.empty')}</p>;
  }
  return (
    <>
      <div className="table-wrapper">
        <table className="data-table">
          <caption>{t('audit.tableCaption')}</caption>
          <thead>
            <tr>
              <th scope="col">{t('audit.columnDate')}</th>
              <th scope="col">{t('audit.columnActor')}</th>
              <th scope="col">{t('audit.columnEventType')}</th>
              <th scope="col">{t('audit.columnTarget')}</th>
            </tr>
          </thead>
          <tbody>
            {page.items.map((entry) => (
              <tr key={entry.id}>
                <td>
                  <bdi>{formatDateTime(entry.occurredAt)}</bdi>
                </td>
                <td>
                  <bdi>{entry.actor}</bdi>
                </td>
                <td>{auditEventLabel(t, entry.eventType)}</td>
                <td>
                  <bdi className="pseudonym">{entry.personPseudonym ?? t('audit.notProvided')}</bdi>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <nav className="pagination" aria-label={t('audit.paginationLabel')}>
        <button
          type="button"
          className="button button-secondary"
          onClick={onPrevious}
          disabled={page.page <= 0}
        >
          {t('audit.paginationPrevious')}
        </button>
        <p className="pagination-status">
          {t('audit.paginationStatus', {
            page: page.page + 1,
            totalPages: page.totalPages,
            total: page.totalElements,
          })}
        </p>
        <button
          type="button"
          className="button button-secondary"
          onClick={onNext}
          disabled={page.page >= page.totalPages - 1}
        >
          {t('audit.paginationNext')}
        </button>
      </nav>
    </>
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
    if (next.personId !== undefined) {
      setErrors((current) => ({ ...current, person: undefined }));
    }
  }

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const validation = validateFilters(filters);
    if (validation.period !== undefined || validation.person !== undefined) {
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
    content = (
      <p role="status" className="muted">
        {t('audit.loading')}
      </p>
    );
  } else if (state.status === 'error') {
    content = (
      <div className="status-panel">
        <p role="alert">{t(auditErrorKey(state.reason))}</p>
        {state.reason === 'retryable' && (
          <button type="button" className="button" onClick={handleRetry}>
            {t('audit.retry')}
          </button>
        )}
      </div>
    );
  } else {
    content = <AuditTable page={state.page} onPrevious={handlePrevious} onNext={handleNext} />;
  }

  return (
    <div className="page">
      <h2>{t('audit.title')}</h2>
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
