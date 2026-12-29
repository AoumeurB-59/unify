import { useEffect, useState, type SubmitEvent } from 'react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Checkbox } from '@/components/ui/checkbox';
import { Label } from '@/components/ui/label';
import { SelectNative } from '@/components/ui/select-native';
import { ErrorPanel } from '@/components/patterns/error-panel';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import type { UserAccount, UserAccountApi } from '../api/accounts';
import {
  SELF_SERVICE_PROFILE_CODE,
  type EffectivePermission,
  type ProfileApi,
  type ProfileCatalogEntry,
  type ProfileCode,
} from '../api/profile';
import {
  accountLoadErrorKey,
  classifyAccountLoadError,
  mapAccountMutationError,
  type AccountLoadErrorReason,
} from '../accounts/errors';
import { formatDate, formatTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import type { Language, TranslationKey, TranslationParams } from '../i18n/translations';
import { hasEffectivePermission } from '../permissions/effective';
import { indexProfiles, profileLabel, type ProfileMetadataByCode } from '../profiles/metadata';
import { ConfirmDialog } from './ConfirmDialog';
import { ProfileBadge } from './ProfileBadges';

const TITLE_ID = 'person-account-title';
const ASSIGN_SELECT_ID = 'person-account-assign-profile';

type AccountErrorReason = Exclude<AccountLoadErrorReason, 'absent'>;

type AccountState =
  | { status: 'loading' }
  | { status: 'absent' }
  | { status: 'ready'; account: UserAccount }
  | { status: 'error'; reason: AccountErrorReason };

type PendingAction =
  | { kind: 'deactivate' }
  | { kind: 'revokeSessions' }
  | { kind: 'deleteAccount' }
  | { kind: 'removeProfile'; profile: ProfileCode };

interface Feedback {
  key: TranslationKey;
  params?: TranslationParams;
}

const DIALOG_KEYS: Record<
  PendingAction['kind'],
  { title: TranslationKey; message: TranslationKey }
> = {
  deactivate: {
    title: 'accounts.dialog.deactivateTitle',
    message: 'accounts.dialog.deactivateMessage',
  },
  revokeSessions: {
    title: 'accounts.dialog.revokeTitle',
    message: 'accounts.dialog.revokeMessage',
  },
  deleteAccount: {
    title: 'accounts.dialog.deleteTitle',
    message: 'accounts.dialog.deleteMessage',
  },
  removeProfile: {
    title: 'accounts.dialog.removeProfileTitle',
    message: 'accounts.dialog.removeProfileMessage',
  },
};

function formatCreatedAt(createdAt: string): string {
  const date = new Date(createdAt);
  if (Number.isNaN(date.getTime())) {
    return createdAt;
  }
  return `${formatDate(date)} ${formatTime(date)}`;
}

function pendingActionMessageParams(
  action: PendingAction | null,
  metadataByCode: ProfileMetadataByCode,
  language: Language,
): TranslationParams | undefined {
  if (action?.kind !== 'removeProfile') {
    return undefined;
  }
  return { profile: profileLabel(metadataByCode, action.profile, language) };
}

interface InviteAccountFormProps {
  catalog: readonly ProfileCatalogEntry[];
  metadataByCode: ProfileMetadataByCode;
  submitting: boolean;
  onSubmit: (profiles: ProfileCode[]) => void;
}

function InviteAccountForm({
  catalog,
  metadataByCode,
  submitting,
  onSubmit,
}: InviteAccountFormProps) {
  const { t, language } = useI18n();
  const [selected, setSelected] = useState<ReadonlySet<ProfileCode>>(
    () => new Set([SELF_SERVICE_PROFILE_CODE]),
  );
  const inviteCodes: readonly ProfileCode[] =
    catalog.length > 0 ? catalog.map((profile) => profile.code) : [SELF_SERVICE_PROFILE_CODE];

  function handleToggle(code: ProfileCode, checked: boolean) {
    setSelected((current) => {
      const next = new Set(current);
      if (checked) {
        next.add(code);
      } else {
        next.delete(code);
      }
      return next;
    });
  }

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    onSubmit(inviteCodes.filter((code) => selected.has(code)));
  }

  return (
    <form
      className="flex flex-col gap-4 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm sm:p-6"
      noValidate
      onSubmit={handleSubmit}
    >
      <div className="space-y-1">
        <h4 className="m-0">{t('accounts.inviteTitle')}</h4>
        <p className="m-0 text-sm text-muted-foreground">{t('accounts.inviteHint')}</p>
      </div>
      <fieldset className="flex flex-col gap-3 rounded-lg border border-border p-4">
        <legend className="px-1 text-sm font-semibold text-muted-foreground">
          {t('accounts.profilesLegend')}
        </legend>
        {inviteCodes.map((code) => {
          const isSelfService = code === SELF_SERVICE_PROFILE_CODE;
          return (
            <div key={code} className="flex flex-col gap-0.5">
              <Label className="flex min-h-11 cursor-pointer items-center gap-2 font-normal text-foreground">
                <Checkbox
                  name={code}
                  checked={selected.has(code)}
                  disabled={isSelfService}
                  onChange={(event) => {
                    handleToggle(code, event.target.checked);
                  }}
                />
                <span>{profileLabel(metadataByCode, code, language)}</span>
              </Label>
              {isSelfService && (
                <p className="m-0 ps-7 text-sm text-muted-foreground">
                  {t('accounts.selfServiceHint')}
                </p>
              )}
            </div>
          );
        })}
      </fieldset>
      <div className="flex flex-wrap gap-3">
        <Button type="submit" disabled={submitting}>
          {t(submitting ? 'accounts.inviting' : 'accounts.inviteSubmit')}
        </Button>
      </div>
    </form>
  );
}

interface AccountSummaryProps {
  account: UserAccount;
}

function AccountSummary({ account }: AccountSummaryProps) {
  const { t } = useI18n();
  const isActive = account.status === 'ACTIVE';
  const invitationPending = account.invitationStatus === 'PENDING';
  return (
    <dl className="grid grid-cols-[minmax(9rem,max-content)_minmax(0,1fr)] items-center gap-x-6 gap-y-3 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm">
      <dt className="text-sm font-medium text-muted-foreground">{t('accounts.statusLabel')}</dt>
      <dd className="m-0">
        <Badge variant={isActive ? 'success' : 'neutral'}>
          {t(isActive ? 'accounts.statusActive' : 'accounts.statusDisabled')}
        </Badge>
      </dd>
      <dt className="text-sm font-medium text-muted-foreground">
        {t('accounts.invitationStatusLabel')}
      </dt>
      <dd className="m-0">
        <Badge variant={invitationPending ? 'warning' : 'success'}>
          {t(invitationPending ? 'accounts.invitationPending' : 'accounts.invitationAccepted')}
        </Badge>
      </dd>
      <dt className="text-sm font-medium text-muted-foreground">{t('accounts.createdAtLabel')}</dt>
      <dd className="m-0 text-foreground tabular-nums">
        <bdi>{formatCreatedAt(account.createdAt)}</bdi>
      </dd>
    </dl>
  );
}

interface AccountProfileListProps {
  profiles: ProfileCode[];
  metadataByCode: ProfileMetadataByCode;
  busy: boolean;
  canUpdate: boolean;
  onRemove: (profile: ProfileCode) => void;
}

function AccountProfileList({
  profiles,
  metadataByCode,
  busy,
  canUpdate,
  onRemove,
}: AccountProfileListProps) {
  const { t, language } = useI18n();
  const label = t('accounts.profilesLabel');
  return (
    <div className="space-y-3">
      <h4 className="m-0">{label}</h4>
      <ul className="flex list-none flex-col gap-2 p-0" aria-label={label}>
        {profiles.map((code) => {
          const metadata = metadataByCode.get(code);
          return (
            <li
              key={code}
              className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border bg-secondary px-3 py-1.5"
            >
              <ProfileBadge code={code} metadata={metadata} />
              {canUpdate && code !== SELF_SERVICE_PROFILE_CODE && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  aria-label={t('accounts.removeProfileFor', {
                    profile: profileLabel(metadataByCode, code, language),
                  })}
                  disabled={busy}
                  onClick={() => {
                    onRemove(code);
                  }}
                >
                  {t('accounts.removeProfile')}
                </Button>
              )}
            </li>
          );
        })}
      </ul>
    </div>
  );
}

interface ProfileAssignFormProps {
  available: ProfileCode[];
  metadataByCode: ProfileMetadataByCode;
  catalogAvailable: boolean;
  busy: boolean;
  onAssign: (profile: ProfileCode) => void;
}

function ProfileAssignForm({
  available,
  metadataByCode,
  catalogAvailable,
  busy,
  onAssign,
}: ProfileAssignFormProps) {
  const { t, language } = useI18n();
  const [chosenProfile, setChosenProfile] = useState<ProfileCode | null>(null);
  if (!catalogAvailable) {
    return null;
  }
  const firstAvailable = available[0];

  if (firstAvailable === undefined) {
    return <p className="m-0 text-sm text-muted-foreground">{t('accounts.allProfilesAssigned')}</p>;
  }

  const selected =
    chosenProfile !== null && available.includes(chosenProfile) ? chosenProfile : firstAvailable;

  function handleSelect(value: string) {
    const next = available.find((code) => code === value);
    if (next !== undefined) {
      setChosenProfile(next);
    }
  }

  return (
    <form
      className="flex flex-wrap items-end gap-3"
      onSubmit={(event) => {
        event.preventDefault();
        onAssign(selected);
      }}
    >
      <div className="flex min-w-48 flex-1 flex-col gap-1.5 sm:flex-none">
        <Label htmlFor={ASSIGN_SELECT_ID}>{t('accounts.assignLabel')}</Label>
        <SelectNative
          id={ASSIGN_SELECT_ID}
          value={selected}
          disabled={busy}
          onChange={(event) => {
            handleSelect(event.target.value);
          }}
        >
          {available.map((code) => (
            <option key={code} value={code}>
              {profileLabel(metadataByCode, code, language)}
            </option>
          ))}
        </SelectNative>
      </div>
      <Button type="submit" variant="secondary" disabled={busy}>
        {t('accounts.assignButton')}
      </Button>
    </form>
  );
}

interface AccountDetailsProps {
  account: UserAccount;
  catalog: readonly ProfileCatalogEntry[];
  metadataByCode: ProfileMetadataByCode;
  busy: boolean;
  canUpdate: boolean;
  canDelete: boolean;
  onResend: () => void;
  onAssign: (profile: ProfileCode) => void;
  onRemove: (profile: ProfileCode) => void;
  onReactivate: () => void;
  onRequestAction: (action: PendingAction) => void;
}

function AccountDetails({
  account,
  catalog,
  metadataByCode,
  busy,
  canUpdate,
  canDelete,
  onResend,
  onAssign,
  onRemove,
  onReactivate,
  onRequestAction,
}: AccountDetailsProps) {
  const { t } = useI18n();
  const available = catalog
    .map((profile) => profile.code)
    .filter((code) => !account.profiles.includes(code));

  return (
    <>
      <AccountSummary account={account} />
      <div className="grid gap-5 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm md:grid-cols-2">
        <AccountProfileList
          profiles={account.profiles}
          metadataByCode={metadataByCode}
          busy={busy}
          canUpdate={canUpdate}
          onRemove={onRemove}
        />
        {canUpdate && (
          <ProfileAssignForm
            available={available}
            metadataByCode={metadataByCode}
            catalogAvailable={catalog.length > 0}
            busy={busy}
            onAssign={onAssign}
          />
        )}
      </div>
      {(canUpdate || canDelete) && (
        <div className="space-y-3">
          <h4 className="m-0">{t('accounts.actionsTitle')}</h4>
          <div className="flex flex-wrap gap-3">
            {canUpdate && account.invitationStatus === 'PENDING' && (
              <Button type="button" variant="secondary" disabled={busy} onClick={onResend}>
                {t('accounts.resendInvitation')}
              </Button>
            )}
            {canUpdate &&
              (account.status === 'ACTIVE' ? (
                <Button
                  type="button"
                  variant="outline"
                  disabled={busy}
                  onClick={() => {
                    onRequestAction({ kind: 'deactivate' });
                  }}
                >
                  {t('accounts.deactivate')}
                </Button>
              ) : (
                <Button type="button" disabled={busy} onClick={onReactivate}>
                  {t('accounts.reactivate')}
                </Button>
              ))}
            {canUpdate && (
              <Button
                type="button"
                variant="outline"
                disabled={busy}
                onClick={() => {
                  onRequestAction({ kind: 'revokeSessions' });
                }}
              >
                {t('accounts.revokeSessions')}
              </Button>
            )}
            {canDelete && (
              <Button
                type="button"
                variant="destructive"
                disabled={busy}
                onClick={() => {
                  onRequestAction({ kind: 'deleteAccount' });
                }}
              >
                {t('accounts.deleteAccount')}
              </Button>
            )}
          </div>
        </div>
      )}
    </>
  );
}

interface PersonAccountSectionProps {
  accountApi: UserAccountApi;
  profileApi: ProfileApi;
  accessToken: string;
  personId: string;
  effectivePermissions?: readonly EffectivePermission[];
}

function accountPermissions(effectivePermissions: readonly EffectivePermission[] | undefined): {
  create: boolean;
  update: boolean;
  delete: boolean;
} {
  if (effectivePermissions === undefined) {
    return { create: true, update: true, delete: true };
  }
  return {
    create: hasEffectivePermission(effectivePermissions, 'identity', 'account', 'CREATE'),
    update: hasEffectivePermission(effectivePermissions, 'identity', 'account', 'UPDATE'),
    delete: hasEffectivePermission(effectivePermissions, 'identity', 'account', 'DELETE'),
  };
}

export function PersonAccountSection({
  accountApi,
  profileApi,
  accessToken,
  personId,
  effectivePermissions,
}: PersonAccountSectionProps) {
  const { t, language } = useI18n();
  const {
    create: canCreateAccount,
    update: canUpdateAccount,
    delete: canDeleteAccount,
  } = accountPermissions(effectivePermissions);
  const [state, setState] = useState<AccountState>({ status: 'loading' });
  const [catalog, setCatalog] = useState<ProfileCatalogEntry[]>([]);
  const [attempt, setAttempt] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [pendingAction, setPendingAction] = useState<PendingAction | null>(null);
  const [success, setSuccess] = useState<Feedback | null>(null);
  const [actionError, setActionError] = useState<TranslationKey | null>(null);
  const metadataByCode = indexProfiles(catalog);

  useEffect(() => {
    let cancelled = false;

    async function load() {
      const [accountResult, profilesResult] = await Promise.allSettled([
        accountApi.getAccount(accessToken, personId),
        profileApi.listProfiles(accessToken),
      ]);
      if (cancelled) {
        return;
      }
      setCatalog(profilesResult.status === 'fulfilled' ? profilesResult.value : []);
      if (accountResult.status === 'fulfilled') {
        setState({ status: 'ready', account: accountResult.value });
      } else {
        const reason = classifyAccountLoadError(accountResult.reason);
        if (reason === 'absent') {
          setState({ status: 'absent' });
        } else {
          setState({ status: 'error', reason });
        }
      }
    }

    void load();
    return () => {
      cancelled = true;
    };
  }, [accessToken, accountApi, attempt, personId, profileApi]);

  function showAccount(account: UserAccount) {
    setState({ status: 'ready', account });
  }

  async function runMutation<T>(
    operation: () => Promise<T>,
    successFeedback: Feedback,
    onDone: (result: T) => void,
  ) {
    if (submitting) {
      return;
    }
    setSubmitting(true);
    setSuccess(null);
    setActionError(null);
    try {
      const result = await operation();
      onDone(result);
      setSuccess(successFeedback);
    } catch (caught) {
      setActionError(mapAccountMutationError(caught));
    } finally {
      setSubmitting(false);
      setPendingAction(null);
    }
  }

  function handleInvite(profiles: ProfileCode[]) {
    void runMutation(
      () => accountApi.inviteAccount(accessToken, personId, profiles),
      { key: 'accounts.success.invitationSent' },
      showAccount,
    );
  }

  function handleResend() {
    void runMutation(
      () => accountApi.resendInvitation(accessToken, personId),
      { key: 'accounts.success.invitationResent' },
      showAccount,
    );
  }

  function handleAssign(profile: ProfileCode) {
    const label = profileLabel(metadataByCode, profile, language);
    void runMutation(
      () => accountApi.assignProfile(accessToken, personId, profile),
      { key: 'accounts.success.profileAssigned', params: { profile: label } },
      showAccount,
    );
  }

  function handleRemove(profile: ProfileCode) {
    const label = profileLabel(metadataByCode, profile, language);
    void runMutation(
      () => accountApi.removeProfile(accessToken, personId, profile),
      { key: 'accounts.success.profileRemoved', params: { profile: label } },
      showAccount,
    );
  }

  function handleRequestRemove(profile: ProfileCode) {
    setActionError(null);
    setSuccess(null);
    setPendingAction({ kind: 'removeProfile', profile });
  }

  function handleDeactivate() {
    void runMutation(
      () => accountApi.deactivateAccount(accessToken, personId),
      { key: 'accounts.success.accountDeactivated' },
      showAccount,
    );
  }

  function handleReactivate() {
    void runMutation(
      () => accountApi.reactivateAccount(accessToken, personId),
      { key: 'accounts.success.accountReactivated' },
      showAccount,
    );
  }

  function handleRevokeSessions() {
    void runMutation(
      async () => {
        await accountApi.revokeSessions(accessToken, personId);
      },
      { key: 'accounts.success.sessionsRevoked' },
      () => undefined,
    );
  }

  function handleDelete() {
    void runMutation(
      () => accountApi.deleteAccount(accessToken, personId),
      { key: 'accounts.success.accountDeleted' },
      () => {
        setState({ status: 'absent' });
      },
    );
  }

  function handleConfirmPending() {
    if (pendingAction === null) {
      return;
    }
    switch (pendingAction.kind) {
      case 'deactivate':
        handleDeactivate();
        break;
      case 'revokeSessions':
        handleRevokeSessions();
        break;
      case 'deleteAccount':
        handleDelete();
        break;
      case 'removeProfile':
        handleRemove(pendingAction.profile);
        break;
    }
  }

  function handleRequestAction(action: PendingAction) {
    setActionError(null);
    setSuccess(null);
    setPendingAction(action);
  }

  function handleCancelAction() {
    if (!submitting) {
      setPendingAction(null);
    }
  }

  function handleRetry() {
    setState({ status: 'loading' });
    setAttempt((value) => value + 1);
  }

  let content;
  if (state.status === 'loading') {
    content = <LoadingSkeleton label={t('accounts.loading')} variant="list" rows={2} />;
  } else if (state.status === 'error') {
    const message = t(accountLoadErrorKey(state.reason));
    content =
      state.reason === 'retryable' ? (
        <ErrorPanel message={message} onRetry={handleRetry} retryLabel={t('accounts.retry')} />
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
        {actionError !== null && (
          <Alert variant="danger">
            <AlertDescription>{t(actionError)}</AlertDescription>
          </Alert>
        )}
        {state.status === 'absent' ? (
          canCreateAccount ? (
            <InviteAccountForm
              catalog={catalog}
              metadataByCode={metadataByCode}
              submitting={submitting}
              onSubmit={handleInvite}
            />
          ) : (
            <p className="m-0 text-sm text-muted-foreground">{t('accounts.inviteNotAllowed')}</p>
          )
        ) : (
          <AccountDetails
            account={state.account}
            catalog={catalog}
            metadataByCode={metadataByCode}
            busy={submitting}
            canUpdate={canUpdateAccount}
            canDelete={canDeleteAccount}
            onResend={handleResend}
            onAssign={handleAssign}
            onRemove={handleRequestRemove}
            onReactivate={handleReactivate}
            onRequestAction={handleRequestAction}
          />
        )}
      </>
    );
  }

  const dialog = pendingAction === null ? null : DIALOG_KEYS[pendingAction.kind];
  const dialogParams = pendingActionMessageParams(pendingAction, metadataByCode, language);

  return (
    <section className="space-y-4" aria-labelledby={TITLE_ID}>
      <h3 id={TITLE_ID}>{t('accounts.title')}</h3>
      {content}
      {dialog !== null && (
        <ConfirmDialog
          title={t(dialog.title)}
          message={t(dialog.message, dialogParams)}
          confirmLabel={t('accounts.dialog.confirm')}
          cancelLabel={t('accounts.dialog.cancel')}
          submittingLabel={t('accounts.dialog.submitting')}
          submitting={submitting}
          onConfirm={handleConfirmPending}
          onCancel={handleCancelAction}
        />
      )}
    </section>
  );
}
