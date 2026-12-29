import { Alert, AlertDescription } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import {
  Table,
  TableBody,
  TableCaption,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table';
import { DataTable, type DataTableColumn } from '@/components/patterns/data-table';
import { EmptyState } from '@/components/patterns/empty-state';
import { ErrorPanel } from '@/components/patterns/error-panel';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { PageHeader } from '@/components/patterns/page-header';
import { HistoryIcon, KeyRoundIcon } from 'lucide-react';
import { useEffect, useState } from 'react';
import {
  DEFAULT_HISTORY_PAGE_SIZE,
  type Permission,
  type PermissionMatrix,
  type PermissionMatrixApi,
  type PermissionMatrixChange,
  type PermissionMatrixChangePage,
  type PermissionTarget,
  type ProfilePermissions,
} from '../api/permissions';
import type { EffectivePermission, ProfileApi, ProfileCode, ProfileDetails } from '../api/profile';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { ProfileBadge } from '../components/ProfileBadges';
import { formatDateTime, formatPersonName } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey, TranslationParams } from '../i18n/translations';
import { hasEffectivePermission } from '../permissions/effective';
import {
  classifyPermissionLoadError,
  mapPermissionMutationError,
  permissionErrorKey,
  type PermissionLoadErrorReason,
} from '../permissions/errors';
import { permissionLabel, samePermission } from '../permissions/labels';
import { indexProfiles, profileLabel, type ProfileMetadataByCode } from '../profiles/metadata';

const HISTORY_TABLE_ID = 'permissions-history-title';
const MATRIX_TABLE_ID = 'permissions-matrix-title';
const EFFECTIVE_TABLE_ID = 'permissions-effective-title';

const DIALOG_KEYS: Record<
  PendingChange['action'],
  { title: TranslationKey; message: TranslationKey }
> = {
  grant: {
    title: 'permissions.dialog.grantTitle',
    message: 'permissions.dialog.grantMessage',
  },
  revoke: {
    title: 'permissions.dialog.revokeTitle',
    message: 'permissions.dialog.revokeMessage',
  },
};

type MatrixState =
  | { status: 'loading' }
  | { status: 'ready'; matrix: PermissionMatrix; profileDetails: readonly ProfileDetails[] }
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
  profileApi: ProfileApi;
  accessToken: string;
  effectivePermissions?: readonly EffectivePermission[];
}

function EffectivePermissionsSection({
  profiles,
  metadataByCode,
}: {
  profiles: ProfilePermissions[];
  metadataByCode: ProfileMetadataByCode;
}) {
  const { t } = useI18n();
  return (
    <section className="space-y-3" aria-labelledby={EFFECTIVE_TABLE_ID}>
      <h3 id={EFFECTIVE_TABLE_ID} className="m-0">
        {t('permissions.effectiveTitle')}
      </h3>
      <div className="grid grid-cols-[repeat(auto-fit,minmax(16rem,1fr))] gap-4">
        {profiles.map((profilePermissions) => {
          const headingId = `permissions-effective-${profilePermissions.profile}`;
          return (
            <article
              key={profilePermissions.profile}
              className="flex flex-col gap-3 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm"
              aria-labelledby={headingId}
            >
              <h4 id={headingId} className="m-0">
                <ProfileBadge
                  code={profilePermissions.profile}
                  metadata={metadataByCode.get(profilePermissions.profile)}
                />
              </h4>
              {profilePermissions.effectivePermissions.length === 0 ? (
                <p className="m-0 text-sm text-muted-foreground">{t('permissions.noEffective')}</p>
              ) : (
                <ul className="m-0 flex list-inside list-disc flex-col gap-1.5 ps-4 text-sm">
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
  metadataByCode: ProfileMetadataByCode;
  canUpdate: boolean;
  onRequestChange: (change: PendingChange) => void;
}

function PermissionCell({
  permission,
  profile,
  profilePermissions,
  metadataByCode,
  canUpdate,
  onRequestChange,
}: PermissionCellProps) {
  const { t, language } = useI18n();
  const granted = profilePermissions.permissions.some((item) => samePermission(item, permission));
  const label = permissionLabel(t, permission);
  const profileName = profileLabel(metadataByCode, profile, language);

  if (!granted) {
    return (
      <TableCell>
        <div className="flex flex-wrap items-center gap-2">
          {canUpdate ? (
            <Button
              type="button"
              variant="secondary"
              size="sm"
              aria-label={t('permissions.grantAction', {
                permission: label,
                profile: profileName,
              })}
              onClick={() => {
                onRequestChange({ profile, permission, action: 'grant' });
              }}
            >
              {t('permissions.grant')}
            </Button>
          ) : (
            <Badge variant="neutral">{t('permissions.notGranted')}</Badge>
          )}
        </div>
      </TableCell>
    );
  }

  return (
    <TableCell>
      <div className="flex flex-wrap items-center gap-2">
        <Badge variant="success">{t('permissions.granted')}</Badge>
        {permission.removable && canUpdate && (
          <Button
            type="button"
            variant="secondary"
            size="sm"
            aria-label={t('permissions.revokeAction', {
              permission: label,
              profile: profileName,
            })}
            onClick={() => {
              onRequestChange({ profile, permission, action: 'revoke' });
            }}
          >
            {t('permissions.revoke')}
          </Button>
        )}
      </div>
    </TableCell>
  );
}

interface PermissionMatrixTableProps {
  matrix: PermissionMatrix;
  metadataByCode: ProfileMetadataByCode;
  canUpdate: boolean;
  onRequestChange: (change: PendingChange) => void;
}

function PermissionMatrixTable({
  matrix,
  metadataByCode,
  canUpdate,
  onRequestChange,
}: PermissionMatrixTableProps) {
  const { t } = useI18n();
  if (matrix.catalog.length === 0) {
    return <EmptyState icon={<KeyRoundIcon />} title={t('permissions.emptyCatalog')} />;
  }
  return (
    <Table>
      <TableCaption>{t('permissions.tableCaption')}</TableCaption>
      <TableHeader>
        <TableRow>
          <TableHead scope="col">{t('permissions.columnPermission')}</TableHead>
          {matrix.profiles.map((profilePermissions) => (
            <TableHead key={profilePermissions.profile} scope="col">
              <ProfileBadge
                code={profilePermissions.profile}
                metadata={metadataByCode.get(profilePermissions.profile)}
              />
            </TableHead>
          ))}
        </TableRow>
      </TableHeader>
      <TableBody>
        {matrix.catalog.map((permission) => {
          const label = permissionLabel(t, permission);
          return (
            <TableRow key={`${permission.module}/${permission.feature}/${permission.action}`}>
              <TableHead
                scope="row"
                className="h-auto min-h-11 py-3 text-sm font-medium whitespace-normal text-foreground"
              >
                <div className="flex flex-wrap items-center gap-2">
                  <span>{label}</span>
                  {!permission.removable && (
                    <Badge variant="warning">{t('permissions.locked')}</Badge>
                  )}
                </div>
              </TableHead>
              {matrix.profiles.map((profilePermissions) => (
                <PermissionCell
                  key={profilePermissions.profile}
                  permission={permission}
                  profile={profilePermissions.profile}
                  profilePermissions={profilePermissions}
                  metadataByCode={metadataByCode}
                  canUpdate={canUpdate}
                  onRequestChange={onRequestChange}
                />
              ))}
            </TableRow>
          );
        })}
      </TableBody>
    </Table>
  );
}

function GrantBadge({ granted }: { granted: boolean }) {
  const { t } = useI18n();
  return (
    <Badge variant={granted ? 'success' : 'neutral'}>
      {t(granted ? 'permissions.granted' : 'permissions.notGranted')}
    </Badge>
  );
}

interface HistoryTableProps {
  page: PermissionMatrixChangePage;
  metadataByCode: ProfileMetadataByCode;
  onPrevious: () => void;
  onNext: () => void;
}

function HistoryTable({ page, metadataByCode, onPrevious, onNext }: HistoryTableProps) {
  const { t, language } = useI18n();
  if (page.items.length === 0) {
    return <EmptyState icon={<HistoryIcon />} title={t('permissions.historyEmpty')} />;
  }

  const columns: readonly DataTableColumn<PermissionMatrixChange>[] = [
    {
      key: 'date',
      header: t('permissions.historyColumnDate'),
      cell: (change) => (
        <bdi className="whitespace-nowrap tabular-nums">{formatDateTime(change.occurredAt)}</bdi>
      ),
    },
    {
      key: 'actor',
      header: t('permissions.historyColumnActor'),
      cell: (change) => (
        <bdi>
          {formatPersonName(change.actorFirstName, change.actorLastName) ??
            t('permissions.historyUnknownActor')}
        </bdi>
      ),
    },
    {
      key: 'profile',
      header: t('permissions.historyColumnProfile'),
      cell: (change) => profileLabel(metadataByCode, change.profile, language),
    },
    {
      key: 'permission',
      header: t('permissions.historyColumnPermission'),
      cell: (change) => permissionLabel(t, change.permission),
    },
    {
      key: 'before',
      header: t('permissions.historyColumnBefore'),
      cell: (change) => <GrantBadge granted={change.grantedBefore} />,
    },
    {
      key: 'after',
      header: t('permissions.historyColumnAfter'),
      cell: (change) => <GrantBadge granted={change.grantedAfter} />,
    },
  ];

  return (
    <div className="space-y-4">
      <DataTable
        caption={t('permissions.historyCaption')}
        columns={columns}
        rows={page.items}
        getRowKey={(change) => change.id}
      />
      <nav
        className="flex flex-wrap items-center justify-between gap-3"
        aria-label={t('permissions.historyPaginationLabel')}
      >
        <Button type="button" variant="secondary" onClick={onPrevious} disabled={page.page <= 0}>
          {t('permissions.historyPrevious')}
        </Button>
        <p className="m-0 text-sm font-semibold text-muted-foreground tabular-nums">
          <bdi>
            {t('permissions.historyPaginationStatus', {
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
          {t('permissions.historyNext')}
        </Button>
      </nav>
    </div>
  );
}

interface HistorySectionProps {
  state: HistoryState;
  metadataByCode: ProfileMetadataByCode;
  onRetry: () => void;
  onPrevious: () => void;
  onNext: () => void;
}

function HistorySection({
  state,
  metadataByCode,
  onRetry,
  onPrevious,
  onNext,
}: HistorySectionProps) {
  const { t } = useI18n();
  let content;
  if (state.status === 'loading') {
    content = <LoadingSkeleton label={t('permissions.historyLoading')} variant="table" rows={3} />;
  } else if (state.status === 'error') {
    const message = t(permissionErrorKey(state.reason, 'history'));
    content =
      state.reason === 'retryable' ? (
        <ErrorPanel message={message} onRetry={onRetry} retryLabel={t('permissions.retry')} />
      ) : (
        <ErrorPanel message={message} />
      );
  } else {
    content = (
      <HistoryTable
        page={state.page}
        metadataByCode={metadataByCode}
        onPrevious={onPrevious}
        onNext={onNext}
      />
    );
  }
  return (
    <section className="space-y-3" aria-labelledby={HISTORY_TABLE_ID}>
      <h3 id={HISTORY_TABLE_ID} className="m-0">
        {t('permissions.historyTitle')}
      </h3>
      {content}
    </section>
  );
}

interface PermissionConfirmDialogProps {
  change: PendingChange;
  metadataByCode: ProfileMetadataByCode;
  submitting: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

function PermissionConfirmDialog({
  change,
  metadataByCode,
  submitting,
  onConfirm,
  onCancel,
}: PermissionConfirmDialogProps) {
  const { t, language } = useI18n();
  const copy = DIALOG_KEYS[change.action];
  return (
    <ConfirmDialog
      title={t(copy.title)}
      message={t(copy.message, {
        permission: permissionLabel(t, change.permission),
        profile: profileLabel(metadataByCode, change.profile, language),
      })}
      confirmLabel={t('permissions.dialog.confirm')}
      cancelLabel={t('permissions.dialog.cancel')}
      submittingLabel={t('permissions.dialog.submitting')}
      submitting={submitting}
      confirmVariant={change.action === 'grant' ? 'default' : 'destructive'}
      onConfirm={onConfirm}
      onCancel={onCancel}
    />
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

export function PermissionsMatrixPage({
  permissionApi,
  profileApi,
  accessToken,
  effectivePermissions,
}: PermissionsMatrixPageProps) {
  const { t, language } = useI18n();
  const canUpdate =
    effectivePermissions === undefined ||
    hasEffectivePermission(effectivePermissions, 'identity', 'permission-matrix', 'UPDATE');
  const [matrixState, setMatrixState] = useState<MatrixState>({ status: 'loading' });
  const [matrixAttempt, setMatrixAttempt] = useState(0);
  const [historyState, setHistoryState] = useState<HistoryState>({ status: 'loading' });
  const [historyPage, setHistoryPage] = useState(0);
  const [historyAttempt, setHistoryAttempt] = useState(0);
  const [pending, setPending] = useState<PendingChange | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [success, setSuccess] = useState<Feedback | null>(null);
  const [mutationError, setMutationError] = useState<TranslationKey | null>(null);
  const metadataByCode = indexProfiles(
    matrixState.status === 'ready' ? matrixState.profileDetails : [],
  );

  useEffect(() => {
    let cancelled = false;

    async function loadMatrix() {
      try {
        const [matrix, profileDetails] = await Promise.all([
          permissionApi.getMatrix(accessToken),
          profileApi.listProfiles(accessToken).catch(() => [] as ProfileDetails[]),
        ]);
        if (!cancelled) {
          setMatrixState({ status: 'ready', matrix, profileDetails });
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
  }, [accessToken, matrixAttempt, permissionApi, profileApi]);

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
          ? {
              status: 'ready',
              matrix: replaceProfilePermissions(current.matrix, result),
              profileDetails: current.profileDetails,
            }
          : current,
      );
      const profileName = profileLabel(metadataByCode, change.profile, language);
      setSuccess({
        key:
          change.action === 'grant' ? 'permissions.success.granted' : 'permissions.success.revoked',
        params: { profile: profileName },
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
    content = <LoadingSkeleton label={t('permissions.loading')} variant="table" rows={4} />;
  } else if (matrixState.status === 'error') {
    const message = t(permissionErrorKey(matrixState.reason));
    content =
      matrixState.reason === 'retryable' ? (
        <ErrorPanel
          message={message}
          onRetry={handleRetryMatrix}
          retryLabel={t('permissions.retry')}
        />
      ) : (
        <ErrorPanel message={message} />
      );
  } else {
    content = (
      <>
        {success !== null && (
          <Alert variant="success" role="status">
            <AlertDescription>{t(success.key, success.params)}</AlertDescription>
          </Alert>
        )}
        {mutationError !== null && (
          <Alert variant="danger">
            <AlertDescription>{t(mutationError)}</AlertDescription>
          </Alert>
        )}
        <EffectivePermissionsSection
          profiles={matrixState.matrix.profiles}
          metadataByCode={metadataByCode}
        />
        <section className="space-y-3" aria-labelledby={MATRIX_TABLE_ID}>
          <h3 id={MATRIX_TABLE_ID} className="m-0">
            {t('permissions.matrixTitle')}
          </h3>
          <p className="m-0 text-sm text-muted-foreground">{t('permissions.lockedHint')}</p>
          <PermissionMatrixTable
            matrix={matrixState.matrix}
            metadataByCode={metadataByCode}
            canUpdate={canUpdate}
            onRequestChange={handleRequestChange}
          />
        </section>
        <HistorySection
          state={historyState}
          metadataByCode={metadataByCode}
          onRetry={handleRetryHistory}
          onPrevious={handlePreviousHistory}
          onNext={handleNextHistory}
        />
        {pending !== null && (
          <PermissionConfirmDialog
            change={pending}
            metadataByCode={metadataByCode}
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
    <div className="space-y-6">
      <PageHeader title={t('permissions.title')} />
      {content}
    </div>
  );
}
