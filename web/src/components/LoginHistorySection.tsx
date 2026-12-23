import {
  Table,
  TableBody,
  TableCaption,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table';
import { buttonVariants } from '@/components/ui/button';
import { useEffect, useState } from 'react';
import {
  DEFAULT_LOGIN_HISTORY_PAGE_SIZE,
  type LoginHistoryApi,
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

interface LoginHistorySectionProps {
  loginHistoryApi: LoginHistoryApi;
  accessToken: string;
}

function LoginHistoryTable({
  page,
  onPrevious,
  onNext,
}: {
  page: LoginHistoryPage;
  onPrevious: () => void;
  onNext: () => void;
}) {
  const { t } = useI18n();
  if (page.items.length === 0) {
    return <p className="text-sm text-muted-foreground">{t('loginHistory.empty')}</p>;
  }
  return (
    <>
      <Table>
        <TableCaption>{t('loginHistory.tableCaption')}</TableCaption>
        <TableHeader>
          <TableRow>
            <TableHead scope="col">{t('loginHistory.columnDate')}</TableHead>
            <TableHead scope="col">{t('loginHistory.columnEventType')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {page.items.map((entry) => (
            <TableRow key={entry.id}>
              <TableCell>
                <bdi>{formatDateTime(entry.occurredAt)}</bdi>
              </TableCell>
              <TableCell>{auditEventLabel(t, entry.eventType)}</TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
      <nav
        className="mt-4 flex flex-wrap items-center justify-between gap-3"
        aria-label={t('loginHistory.paginationLabel')}
      >
        <button
          type="button"
          className={buttonVariants({ variant: 'secondary' })}
          onClick={onPrevious}
          disabled={page.page <= 0}
        >
          {t('loginHistory.paginationPrevious')}
        </button>
        <p className="m-0 font-semibold text-muted-foreground">
          {t('loginHistory.paginationStatus', {
            page: page.page + 1,
            totalPages: page.totalPages,
            total: page.totalElements,
          })}
        </p>
        <button
          type="button"
          className={buttonVariants({ variant: 'secondary' })}
          onClick={onNext}
          disabled={page.page >= page.totalPages - 1}
        >
          {t('loginHistory.paginationNext')}
        </button>
      </nav>
    </>
  );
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
      <p role="status" className="text-sm text-muted-foreground">
        {t('loginHistory.loading')}
      </p>
    );
  } else if (state.status === 'error') {
    content = (
      <div className="flex max-w-xl flex-col items-start gap-3 rounded-xl border border-border bg-card p-6 text-card-foreground">
        <p role="alert">{t(loginHistoryErrorKey(state.reason))}</p>
        {state.reason === 'retryable' && (
          <button type="button" className={buttonVariants()} onClick={handleRetry}>
            {t('profile.retry')}
          </button>
        )}
      </div>
    );
  } else {
    content = (
      <LoginHistoryTable page={state.page} onPrevious={handlePrevious} onNext={handleNext} />
    );
  }

  return (
    <section className="mt-7 space-y-3" aria-labelledby={TITLE_ID}>
      <h3 id={TITLE_ID}>{t('loginHistory.title')}</h3>
      {content}
    </section>
  );
}
