import { useEffect, useRef, useState, type KeyboardEvent } from 'react';
import {
  DEFAULT_HISTORY_PAGE_SIZE,
  type Permission,
  type PermissionMatrix,
  type PermissionMatrixApi,
  type PermissionMatrixChangePage,
  type PermissionTarget,
  type ProfilePermissions,
} from '../api/permissions';
import { PROFILE_LABEL_KEYS, type ProfileCode } from '../api/profile';
import { formatDate, formatTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey, TranslationParams } from '../i18n/translations';
import {
  classifyPermissionLoadError,
  mapPermissionMutationError,
  permissionErrorKey,
  type PermissionLoadErrorReason,
} from '../permissions/errors';
import { permissionLabel, samePermission } from '../permissions/labels';

const HISTORY_TABLE_ID = 'permissions-history-title';
const MATRIX_TABLE_ID = 'permissions-matrix-title';
const EFFECTIVE_TABLE_ID = 'permissions-effective-title';
const DIALOG_TITLE_ID = 'permission-dialog-title';
const DIALOG_DESCRIPTION_ID = 'permission-dialog-description';

type MatrixState =
  | { status: 'loading' }
  | { status: 'ready'; matrix: PermissionMatrix }
  | { status: 'error'; reason: PermissionLoadErrorReason };

type HistoryState =
  | { status: 'loading' }
  | { status: 'ready'; page: PermissionMatrixChangePage }
  | { status: 'error'; reason: PermissionLoadErrorReason };

interface PendingChange {
  profile: ProfileCode;
  permission: Permission;
  action: 'grant' | 'revoke';
}

interface Feedback {
  key: TranslationKey;
  params?: TranslationParams;
}

interface PermissionsMatrixPageProps {
  permissionApi: PermissionMatrixApi;
  accessToken: string;
}

function EffectivePermissionsSection({ profiles }: { profiles: ProfilePermissions[] }) {
  const { t } = useI18n();
  return (
    <section className="page-section" aria-labelledby={EFFECTIVE_TABLE_ID}>
      <h3 id={EFFECTIVE_TABLE_ID}>{t('permissions.effectiveTitle')}</h3>
      <div className="card-grid">
        {profiles.map((profilePermissions) => {
          const headingId = `permissions-effective-${profilePermissions.profile}`;
          return (
            <article key={profilePermissions.profile} className="card" aria-labelledby={headingId}>
              <h4 id={headingId}>{t(PROFILE_LABEL_KEYS[profilePermissions.profile])}</h4>
              {profilePermissions.effectivePermissions.length === 0 ? (
                <p className="muted">{t('permissions.noEffective')}</p>
              ) : (
                <ul className="permission-list">
                  {profilePermissions.effectivePermissions.map((permission) => (
                    <li key={`${permission.module}/${permission.feature}/${permission.action}`}>
                      {permissionLabel(t, permission)}
                    </li>
                  ))}
                </ul>
              )}
            </article>
          );
        })}
      </div>
    </section>
  );
}

interface PermissionCellProps {
  permission: Permission;
  profile: ProfileCode;
  profilePermissions: ProfilePermissions;
  onRequestChange: (change: PendingChange) => void;
}

function PermissionCell({
  permission,
  profile,
  profilePermissions,
  onRequestChange,
}: PermissionCellProps) {
  const { t } = useI18n();
  const granted = profilePermissions.permissions.some((item) => samePermission(item, permission));
  const label = permissionLabel(t, permission);
  const profileLabel = t(PROFILE_LABEL_KEYS[profile]);

  if (!granted) {
    return (
      <td>
        <div className="matrix-cell">
          <button
            type="button"
            className="button button-secondary"
            aria-label={t('permissions.grantAction', {
              permission: label,
              profile: profileLabel,
            })}
            onClick={() => {
              onRequestChange({ profile, permission, action: 'grant' });
            }}
          >
            {t('permissions.grant')}
          </button>
        </div>
      </td>
    );
  }

  return (
    <td>
      <div className="matrix-cell">
        <span className="badge">{t('permissions.granted')}</span>
        {permission.removable && (
          <button
            type="button"
            className="button button-secondary"
            aria-label={t('permissions.revokeAction', {
              permission: label,
              profile: profileLabel,
            })}
            onClick={() => {
              onRequestChange({ profile, permission, action: 'revoke' });
            }}
          >
            {t('permissions.revoke')}
          </button>
        )}
      </div>
    </td>
  );
}

interface PermissionMatrixTableProps {
  matrix: PermissionMatrix;
  onRequestChange: (change: PendingChange) => void;
}

function PermissionMatrixTable({ matrix, onRequestChange }: PermissionMatrixTableProps) {
  const { t } = useI18n();
  if (matrix.catalog.length === 0) {
    return <p className="muted">{t('permissions.emptyCatalog')}</p>;
  }
  return (
    <div className="table-wrapper">
      <table className="data-table">
        <caption>{t('permissions.tableCaption')}</caption>
        <thead>
          <tr>
            <th scope="col">{t('permissions.columnPermission')}</th>
            {matrix.profiles.map((profilePermissions) => (
              <th key={profilePermissions.profile} scope="col">
                {t(PROFILE_LABEL_KEYS[profilePermissions.profile])}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {matrix.catalog.map((permission) => {
            const label = permissionLabel(t, permission);
            return (
              <tr key={`${permission.module}/${permission.feature}/${permission.action}`}>
                <th scope="row">
                  <div className="matrix-cell">
                    <span>{label}</span>
                    {!permission.removable && (
                      <span className="badge badge-locked">{t('permissions.locked')}</span>
                    )}
                  </div>
                </th>
                {matrix.profiles.map((profilePermissions) => (
                  <PermissionCell
                    key={profilePermissions.profile}
                    permission={permission}
                    profile={profilePermissions.profile}
                    profilePermissions={profilePermissions}
                    onRequestChange={onRequestChange}
                  />
                ))}
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

interface ConfirmationDialogProps {
  change: PendingChange;
  submitting: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

function ConfirmationDialog({ change, submitting, onConfirm, onCancel }: ConfirmationDialogProps) {
  const { t } = useI18n();
  const confirmRef = useRef<HTMLButtonElement>(null);
  const dialogRef = useRef<HTMLElement>(null);

  useEffect(() => {
    const trigger = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    confirmRef.current?.focus();
    return () => {
      if (trigger?.isConnected) {
        trigger.focus();
      }
    };
  }, []);

  const isGrant = change.action === 'grant';
  const title = t(isGrant ? 'permissions.dialog.grantTitle' : 'permissions.dialog.revokeTitle');
  const message = t(
    isGrant ? 'permissions.dialog.grantMessage' : 'permissions.dialog.revokeMessage',
    {
      permission: permissionLabel(t, change.permission),
      profile: t(PROFILE_LABEL_KEYS[change.profile]),
    },
  );

  function cycleDialogFocus(event: KeyboardEvent<HTMLElement>) {
    const dialog = dialogRef.current;
    if (dialog === null) {
      return;
    }
    const focusable = Array.from(
      dialog.querySelectorAll<HTMLButtonElement>('button:not([disabled])'),
    );
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (first === undefined || last === undefined) {
      return;
    }
    if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    } else if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    }
  }

  function handleKeyDown(event: KeyboardEvent<HTMLElement>) {
    if (event.key === 'Escape' && !submitting) {
      event.stopPropagation();
      onCancel();
    } else if (event.key === 'Tab') {
      cycleDialogFocus(event);
    }
  }

  return (
    <div className="dialog-overlay">
      <section
        ref={dialogRef}
        className="dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby={DIALOG_TITLE_ID}
        aria-describedby={DIALOG_DESCRIPTION_ID}
        onKeyDown={handleKeyDown}
      >
        <h3 id={DIALOG_TITLE_ID}>{title}</h3>
        <p id={DIALOG_DESCRIPTION_ID}>{message}</p>
        <div className="form-actions">
          <button
            ref={confirmRef}
            type="button"
            className="button"
            onClick={onConfirm}
            disabled={submitting}
          >
            {t(submitting ? 'permissions.dialog.submitting' : 'permissions.dialog.confirm')}
          </button>
          <button
            type="button"
            className="button button-secondary"
            onClick={onCancel}
            disabled={submitting}
          >
            {t('permissions.dialog.cancel')}
          </button>
        </div>
      </section>
    </div>
  );
}

function formatOccurredAt(occurredAt: string): string {
  const date = new Date(occurredAt);
  if (Number.isNaN(date.getTime())) {
    return occurredAt;
  }
  return `${formatDate(date)} ${formatTime(date)}`;
}

interface HistoryTableProps {
  page: PermissionMatrixChangePage;
  onPrevious: () => void;
  onNext: () => void;
}

function HistoryTable({ page, onPrevious, onNext }: HistoryTableProps) {
  const { t } = useI18n();
  if (page.items.length === 0) {
    return <p className="muted">{t('permissions.historyEmpty')}</p>;
  }
  return (
    <>
      <div className="table-wrapper">
        <table className="data-table">
          <caption>{t('permissions.historyCaption')}</caption>
          <thead>
            <tr>
              <th scope="col">{t('permissions.historyColumnDate')}</th>
              <th scope="col">{t('permissions.historyColumnActor')}</th>
              <th scope="col">{t('permissions.historyColumnProfile')}</th>
              <th scope="col">{t('permissions.historyColumnPermission')}</th>
              <th scope="col">{t('permissions.historyColumnBefore')}</th>
              <th scope="col">{t('permissions.historyColumnAfter')}</th>
            </tr>
          </thead>
          <tbody>
            {page.items.map((change) => (
              <tr key={change.id}>
                <td>
                  <bdi>{formatOccurredAt(change.occurredAt)}</bdi>
                </td>
                <td>
                  <bdi>{change.actor}</bdi>
                </td>
                <td>{t(PROFILE_LABEL_KEYS[change.profile])}</td>
                <td>{permissionLabel(t, change.permission)}</td>
                <td>
                  {t(change.grantedBefore ? 'permissions.granted' : 'permissions.notGranted')}
                </td>
                <td>{t(change.grantedAfter ? 'permissions.granted' : 'permissions.notGranted')}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <nav className="pagination" aria-label={t('permissions.historyPaginationLabel')}>
        <button
          type="button"
          className="button button-secondary"
          onClick={onPrevious}
          disabled={page.page <= 0}
        >
          {t('permissions.historyPrevious')}
        </button>
        <p className="pagination-status">
          {t('permissions.historyPaginationStatus', {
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
          {t('permissions.historyNext')}
        </button>
      </nav>
    </>
  );
}

interface HistorySectionProps {
  state: HistoryState;
  onRetry: () => void;
  onPrevious: () => void;
  onNext: () => void;
}

function HistorySection({ state, onRetry, onPrevious, onNext }: HistorySectionProps) {
  const { t } = useI18n();
  let content;
  if (state.status === 'loading') {
    content = <p className="muted">{t('permissions.historyLoading')}</p>;
  } else if (state.status === 'error') {
    content = (
      <div className="status-panel">
        <p role="alert">{t(permissionErrorKey(state.reason, 'history'))}</p>
        {state.reason === 'retryable' && (
          <button type="button" className="button" onClick={onRetry}>
            {t('permissions.retry')}
          </button>
        )}
      </div>
    );
  } else {
    content = <HistoryTable page={state.page} onPrevious={onPrevious} onNext={onNext} />;
  }
  return (
    <section className="page-section" aria-labelledby={HISTORY_TABLE_ID}>
      <h3 id={HISTORY_TABLE_ID}>{t('permissions.historyTitle')}</h3>
      {content}
    </section>
  );
}

function replaceProfilePermissions(
  matrix: PermissionMatrix,
  updated: ProfilePermissions,
): PermissionMatrix {
  return {
    ...matrix,
    profiles: matrix.profiles.map((item) => (item.profile === updated.profile ? updated : item)),
  };
}

export function PermissionsMatrixPage({ permissionApi, accessToken }: PermissionsMatrixPageProps) {
  const { t } = useI18n();
  const [matrixState, setMatrixState] = useState<MatrixState>({ status: 'loading' });
  const [matrixAttempt, setMatrixAttempt] = useState(0);
  const [historyState, setHistoryState] = useState<HistoryState>({ status: 'loading' });
  const [historyPage, setHistoryPage] = useState(0);
  const [historyAttempt, setHistoryAttempt] = useState(0);
  const [pending, setPending] = useState<PendingChange | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [success, setSuccess] = useState<Feedback | null>(null);
  const [mutationError, setMutationError] = useState<TranslationKey | null>(null);

  useEffect(() => {
    let cancelled = false;

    async function loadMatrix() {
      try {
        const matrix = await permissionApi.getMatrix(accessToken);
        if (!cancelled) {
          setMatrixState({ status: 'ready', matrix });
        }
      } catch (error) {
        if (!cancelled) {
          setMatrixState({ status: 'error', reason: classifyPermissionLoadError(error) });
        }
      }
    }

    void loadMatrix();
    return () => {
      cancelled = true;
    };
  }, [accessToken, matrixAttempt, permissionApi]);

  useEffect(() => {
    let cancelled = false;

    async function loadHistory() {
      try {
        const page = await permissionApi.listHistory(accessToken, {
          page: historyPage,
          size: DEFAULT_HISTORY_PAGE_SIZE,
        });
        if (!cancelled) {
          setHistoryState({ status: 'ready', page });
        }
      } catch (error) {
        if (!cancelled) {
          setHistoryState({ status: 'error', reason: classifyPermissionLoadError(error) });
        }
      }
    }

    void loadHistory();
    return () => {
      cancelled = true;
    };
  }, [accessToken, historyAttempt, historyPage, permissionApi]);

  function handleRetryMatrix() {
    setMatrixState({ status: 'loading' });
    setMatrixAttempt((value) => value + 1);
  }

  function handleRetryHistory() {
    setHistoryState({ status: 'loading' });
    setHistoryAttempt((value) => value + 1);
  }

  function handlePreviousHistory() {
    setHistoryState({ status: 'loading' });
    setHistoryPage((value) => Math.max(0, value - 1));
  }

  function handleNextHistory() {
    setHistoryState({ status: 'loading' });
    setHistoryPage((value) => value + 1);
  }

  function handleRequestChange(change: PendingChange) {
    setMutationError(null);
    setSuccess(null);
    setPending(change);
  }

  function handleCancelChange() {
    if (!submitting) {
      setPending(null);
    }
  }

  async function handleConfirmChange() {
    if (pending === null || submitting) {
      return;
    }
    const change = pending;
    const target: PermissionTarget = {
      module: change.permission.module,
      feature: change.permission.feature,
      action: change.permission.action,
    };
    setSubmitting(true);
    setMutationError(null);
    setSuccess(null);
    try {
      const result =
        change.action === 'grant'
          ? await permissionApi.grantPermission(accessToken, change.profile, target)
          : await permissionApi.revokePermission(accessToken, change.profile, target);
      setMatrixState((current) =>
        current.status === 'ready'
          ? { status: 'ready', matrix: replaceProfilePermissions(current.matrix, result) }
          : current,
      );
      const profileLabel = t(PROFILE_LABEL_KEYS[change.profile]);
      setSuccess({
        key:
          change.action === 'grant' ? 'permissions.success.granted' : 'permissions.success.revoked',
        params: { profile: profileLabel },
      });
      setPending(null);
      setHistoryPage(0);
      setHistoryAttempt((value) => value + 1);
    } catch (error) {
      setMutationError(mapPermissionMutationError(error));
      setPending(null);
    } finally {
      setSubmitting(false);
    }
  }

  let content;
  if (matrixState.status === 'loading') {
    content = (
      <p role="status" className="muted">
        {t('permissions.loading')}
      </p>
    );
  } else if (matrixState.status === 'error') {
    content = (
      <div className="status-panel">
        <p role="alert">{t(permissionErrorKey(matrixState.reason))}</p>
        {matrixState.reason === 'retryable' && (
          <button type="button" className="button" onClick={handleRetryMatrix}>
            {t('permissions.retry')}
          </button>
        )}
      </div>
    );
  } else {
    content = (
      <>
        {success !== null && (
          <p role="status" className="notice">
            {t(success.key, success.params)}
          </p>
        )}
        {mutationError !== null && (
          <p role="alert" className="alert">
            {t(mutationError)}
          </p>
        )}
        <EffectivePermissionsSection profiles={matrixState.matrix.profiles} />
        <section className="page-section" aria-labelledby={MATRIX_TABLE_ID}>
          <h3 id={MATRIX_TABLE_ID}>{t('permissions.matrixTitle')}</h3>
          <p className="muted">{t('permissions.lockedHint')}</p>
          <PermissionMatrixTable
            matrix={matrixState.matrix}
            onRequestChange={handleRequestChange}
          />
        </section>
        <HistorySection
          state={historyState}
          onRetry={handleRetryHistory}
          onPrevious={handlePreviousHistory}
          onNext={handleNextHistory}
        />
        {pending !== null && (
          <ConfirmationDialog
            change={pending}
            submitting={submitting}
            onConfirm={() => {
              void handleConfirmChange();
            }}
            onCancel={handleCancelChange}
          />
        )}
      </>
    );
  }

  return (
    <div className="page">
      <h2>{t('permissions.title')}</h2>
      {content}
    </div>
  );
}
