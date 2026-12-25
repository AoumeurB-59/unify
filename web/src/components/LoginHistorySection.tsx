import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { DataTable, type DataTableColumn } from '@/components/patterns/data-table';
import { EmptyState } from '@/components/patterns/empty-state';
import { ErrorPanel } from '@/components/patterns/error-panel';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { HistoryIcon } from 'lucide-react';
import { useEffect, useState } from 'react';
import {
  DEFAULT_LOGIN_HISTORY_PAGE_SIZE,
  type LoginHistoryApi,
  type LoginHistoryEntry,
  type LoginHistoryPage,
} from '../api/loginHistory';
import {
  classifyLoginHistoryError,
  loginHistoryErrorKey,
  type LoginHistoryErrorReason,
} from '../audit/errors';
import { auditEventLabel } from '../audit/labels';
import { formatDateTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';

const TITLE_ID = 'login-history-title';

type HistoryState =
  | { status: 'loading' }
  | { status: 'ready'; page: LoginHistoryPage }
  | { status: 'error'; reason: LoginHistoryErrorReason };

interface LoginHistoryTableProps {
  page: LoginHistoryPage;
  onPrevious: () => void;
  onNext: () => void;
}

function LoginHistoryTable({ page, onPrevious, onNext }: LoginHistoryTableProps) {
  const { t } = useI18n();
  if (page.items.length === 0) {
    return <EmptyState icon={<HistoryIcon />} title={t('loginHistory.empty')} />;
  }

  const columns: readonly DataTableColumn<LoginHistoryEntry>[] = [
    {
      key: 'date',
      header: t('loginHistory.columnDate'),
      cell: (entry) => <bdi>{formatDateTime(entry.occurredAt)}</bdi>,
    },
    {
      key: 'eventType',
      header: t('loginHistory.columnEventType'),
      cell: (entry) => auditEventLabel(t, entry.eventType),
    },
  ];

  return (
    <div className="space-y-4">
      <DataTable
        caption={t('loginHistory.tableCaption')}
        columns={columns}
        rows={page.items}
        getRowKey={(entry) => entry.id}
      />
      <nav
        className="flex flex-wrap items-center justify-between gap-3"
        aria-label={t('loginHistory.paginationLabel')}
      >
        <Button type="button" variant="secondary" onClick={onPrevious} disabled={page.page <= 0}>
          {t('loginHistory.paginationPrevious')}
        </Button>
        <p className="m-0 text-sm font-semibold text-muted-foreground">
          {t('loginHistory.paginationStatus', {
            page: page.page + 1,
            totalPages: page.totalPages,
            total: page.totalElements,
          })}
        </p>
        <Button
          type="button"
          variant="secondary"
          onClick={onNext}
          disabled={page.page >= page.totalPages - 1}
        >
          {t('loginHistory.paginationNext')}
        </Button>
      </nav>
    </div>
  );
}

interface LoginHistorySectionProps {
  loginHistoryApi: LoginHistoryApi;
  accessToken: string;
}

export function LoginHistorySection({ loginHistoryApi, accessToken }: LoginHistorySectionProps) {
  const { t } = useI18n();
  const [state, setState] = useState<HistoryState>({ status: 'loading' });
  const [page, setPage] = useState(0);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;

    async function load() {
      try {
        const result = await loginHistoryApi.listMyLoginHistory(accessToken, {
          page,
          size: DEFAULT_LOGIN_HISTORY_PAGE_SIZE,
        });
        if (!cancelled) {
          setState({ status: 'ready', page: result });
        }
      } catch (error) {
        if (!cancelled) {
          setState({ status: 'error', reason: classifyLoginHistoryError(error) });
        }
      }
    }

    void load();
    return () => {
      cancelled = true;
    };
  }, [accessToken, attempt, loginHistoryApi, page]);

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
      <LoadingSkeleton
        label={t('loginHistory.loading')}
        variant="table"
        rows={3}
        className="max-w-2xl"
      />
    );
  } else if (state.status === 'error') {
    const message = t(loginHistoryErrorKey(state.reason));
    content =
      state.reason === 'retryable' ? (
        <ErrorPanel
          message={message}
          onRetry={handleRetry}
          retryLabel={t('profile.retry')}
          className="max-w-xl"
        />
      ) : (
        <Alert variant="danger" className="max-w-xl">
          <AlertDescription>{message}</AlertDescription>
        </Alert>
      );
  } else {
    content = (
      <LoginHistoryTable page={state.page} onPrevious={handlePrevious} onNext={handleNext} />
    );
  }

  return (
    <section className="mt-7 space-y-3" aria-labelledby={TITLE_ID}>
      <h3 id={TITLE_ID} className="m-0">
        {t('loginHistory.title')}
      </h3>
      {content}
    </section>
  );
}
