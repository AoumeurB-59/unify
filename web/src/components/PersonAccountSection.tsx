import { Checkbox } from '@/components/ui/checkbox';
import { Label } from '@/components/ui/label';
import { SelectNative } from '@/components/ui/select-native';
import { buttonVariants } from '@/components/ui/button';
import { useEffect, useState, type SubmitEvent } from 'react';
import type { UserAccount, UserAccountApi } from '../api/accounts';
import { PROFILE_CODES, PROFILE_LABEL_KEYS, type ProfileCode } from '../api/profile';
import {
  accountLoadErrorKey,
  classifyAccountLoadError,
  mapAccountMutationError,
  type AccountLoadErrorReason,
} from '../accounts/errors';
import { formatDate, formatTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey, TranslationParams } from '../i18n/translations';
import { ConfirmDialog } from './ConfirmDialog';

const TITLE_ID = 'person-account-title';
const ASSIGN_SELECT_ID = 'person-account-assign-profile';
const SELF_SERVICE_PROFILE: ProfileCode = 'ELEVE_ADHERENT';

type AccountErrorReason = Exclude<AccountLoadErrorReason, 'absent'>;

type AccountState =
  | { status: 'loading' }
  | { status: 'absent' }
  | { status: 'ready'; account: UserAccount }
  | { status: 'error'; reason: AccountErrorReason };

type PendingAction = 'deactivate' | 'revokeSessions' | 'deleteAccount';

interface Feedback {
  key: TranslationKey;
  params?: TranslationParams;
}

const DIALOG_KEYS: Record<PendingAction, { title: TranslationKey; message: TranslationKey }> = {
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
};

function formatCreatedAt(createdAt: string): string {
  const date = new Date(createdAt);
  if (Number.isNaN(date.getTime())) {
    return createdAt;
  }
  return `${formatDate(date)} ${formatTime(date)}`;
}

interface InviteAccountFormProps {
  submitting: boolean;
  onSubmit: (profiles: ProfileCode[]) => void;
}

function InviteAccountForm({ submitting, onSubmit }: InviteAccountFormProps) {
  const { t } = useI18n();
  const [selected, setSelected] = useState<ReadonlySet<ProfileCode>>(
    () => new Set([SELF_SERVICE_PROFILE]),
  );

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
    onSubmit(PROFILE_CODES.filter((code) => selected.has(code)));
  }

  return (
    <form
      className="flex flex-col gap-4 rounded-xl border border-border bg-card p-5"
      noValidate
      onSubmit={handleSubmit}
    >
      <h4>{t('accounts.inviteTitle')}</h4>
      <p className="text-sm text-muted-foreground">{t('accounts.inviteHint')}</p>
      <fieldset className="flex flex-col gap-3 rounded-lg border border-border p-4">
        <legend>{t('accounts.profilesLegend')}</legend>
        {PROFILE_CODES.map((code) => {
          const isSelfService = code === SELF_SERVICE_PROFILE;
          return (
            <div key={code} className="flex flex-col gap-0.5">
              <label className="flex items-center gap-2 font-normal text-foreground">
                <Checkbox
                  name={code}
                  checked={selected.has(code)}
                  disabled={isSelfService}
                  onChange={(event) => {
                    handleToggle(code, event.target.checked);
                  }}
                />
                <span>{t(PROFILE_LABEL_KEYS[code])}</span>
              </label>
              {isSelfService && (
                <p className="text-sm text-muted-foreground">{t('accounts.selfServiceHint')}</p>
              )}
            </div>
          );
        })}
      </fieldset>
      <div className="flex flex-wrap gap-3">
        <button type="submit" className={buttonVariants()} disabled={submitting}>
          {t(submitting ? 'accounts.inviting' : 'accounts.inviteSubmit')}
        </button>
      </div>
    </form>
  );
}

interface AccountSummaryProps {
  account: UserAccount;
}

function AccountSummary({ account }: AccountSummaryProps) {
  const { t } = useI18n();
  return (
    <dl className="grid grid-cols-[minmax(9rem,max-content)_1fr] gap-x-5 gap-y-2 rounded-xl border border-border bg-card p-5">
      <dt>{t('accounts.statusLabel')}</dt>
      <dd>
        {t(account.status === 'ACTIVE' ? 'accounts.statusActive' : 'accounts.statusDisabled')}
      </dd>
      <dt>{t('accounts.invitationStatusLabel')}</dt>
      <dd>
        {t(
          account.invitationStatus === 'PENDING'
            ? 'accounts.invitationPending'
            : 'accounts.invitationAccepted',
        )}
      </dd>
      <dt>{t('accounts.createdAtLabel')}</dt>
      <dd>
        <bdi>{formatCreatedAt(account.createdAt)}</bdi>
      </dd>
    </dl>
  );
}

interface AccountProfileListProps {
  profiles: ProfileCode[];
  busy: boolean;
  onRemove: (profile: ProfileCode) => void;
}

function AccountProfileList({ profiles, busy, onRemove }: AccountProfileListProps) {
  const { t } = useI18n();
  const label = t('accounts.profilesLabel');
  return (
    <div>
      <h4>{label}</h4>
      <ul className="flex flex-col gap-2" aria-label={label}>
        {profiles.map((code) => {
          const profileLabel = t(PROFILE_LABEL_KEYS[code]);
          return (
            <li
              key={code}
              className="flex flex-wrap items-center justify-between gap-2 rounded-md border-s-4 border-primary bg-secondary px-3 py-1.5 font-semibold"
            >
              <span>{profileLabel}</span>
              {code !== SELF_SERVICE_PROFILE && (
                <button
                  type="button"
                  className={buttonVariants({ variant: 'secondary' })}
                  aria-label={t('accounts.removeProfileFor', { profile: profileLabel })}
                  disabled={busy}
                  onClick={() => {
                    onRemove(code);
                  }}
                >
                  {t('accounts.removeProfile')}
                </button>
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
  busy: boolean;
  onAssign: (profile: ProfileCode) => void;
}

function ProfileAssignForm({ available, busy, onAssign }: ProfileAssignFormProps) {
  const { t } = useI18n();
  const [chosenProfile, setChosenProfile] = useState<ProfileCode | null>(null);
  const firstAvailable = available[0];

  if (firstAvailable === undefined) {
    return <p className="text-sm text-muted-foreground">{t('accounts.allProfilesAssigned')}</p>;
  }

  const selected =
    chosenProfile !== null && available.includes(chosenProfile) ? chosenProfile : firstAvailable;

  function handleSelect(value: string) {
    const next = PROFILE_CODES.find((code) => code === value);
    if (next !== undefined) {
      setChosenProfile(next);
    }
  }

  return (
    <form
      className="mt-4 flex flex-wrap items-end gap-3"
      onSubmit={(event) => {
        event.preventDefault();
        onAssign(selected);
      }}
    >
      <div className="flex flex-col gap-1.5">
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
              {t(PROFILE_LABEL_KEYS[code])}
            </option>
          ))}
        </SelectNative>
      </div>
      <button type="submit" className={buttonVariants({ variant: 'secondary' })} disabled={busy}>
        {t('accounts.assignButton')}
      </button>
    </form>
  );
}

interface AccountDetailsProps {
  account: UserAccount;
  busy: boolean;
  onResend: () => void;
  onAssign: (profile: ProfileCode) => void;
  onRemove: (profile: ProfileCode) => void;
  onReactivate: () => void;
  onRequestAction: (action: PendingAction) => void;
}

function AccountDetails({
  account,
  busy,
  onResend,
  onAssign,
  onRemove,
  onReactivate,
  onRequestAction,
}: AccountDetailsProps) {
  const { t } = useI18n();
  const available = PROFILE_CODES.filter((code) => !account.profiles.includes(code));

  return (
    <>
      <AccountSummary account={account} />
      <div className="my-5 grid grid-cols-[repeat(auto-fit,minmax(16rem,1fr))] gap-4 rounded-xl border border-border bg-card p-5">
        <AccountProfileList profiles={account.profiles} busy={busy} onRemove={onRemove} />
        <ProfileAssignForm available={available} busy={busy} onAssign={onAssign} />
      </div>
      <h4>{t('accounts.actionsTitle')}</h4>
      <div className="flex flex-wrap gap-3">
        {account.invitationStatus === 'PENDING' && (
          <button
            type="button"
            className={buttonVariants({ variant: 'secondary' })}
            disabled={busy}
            onClick={onResend}
          >
            {t('accounts.resendInvitation')}
          </button>
        )}
        {account.status === 'ACTIVE' ? (
          <button
            type="button"
            className={buttonVariants({ variant: 'secondary' })}
            disabled={busy}
            onClick={() => {
              onRequestAction('deactivate');
            }}
          >
            {t('accounts.deactivate')}
          </button>
        ) : (
          <button
            type="button"
            className={buttonVariants({ variant: 'secondary' })}
            disabled={busy}
            onClick={onReactivate}
          >
            {t('accounts.reactivate')}
          </button>
        )}
        <button
          type="button"
          className={buttonVariants({ variant: 'secondary' })}
          disabled={busy}
          onClick={() => {
            onRequestAction('revokeSessions');
          }}
        >
          {t('accounts.revokeSessions')}
        </button>
        <button
          type="button"
          className={buttonVariants({ variant: 'secondary' })}
          disabled={busy}
          onClick={() => {
            onRequestAction('deleteAccount');
          }}
        >
          {t('accounts.deleteAccount')}
        </button>
      </div>
    </>
  );
}

interface PersonAccountSectionProps {
  accountApi: UserAccountApi;
  accessToken: string;
  personId: string;
}

export function PersonAccountSection({
  accountApi,
  accessToken,
  personId,
}: PersonAccountSectionProps) {
  const { t } = useI18n();
  const [state, setState] = useState<AccountState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [pendingAction, setPendingAction] = useState<PendingAction | null>(null);
  const [success, setSuccess] = useState<Feedback | null>(null);
  const [actionError, setActionError] = useState<TranslationKey | null>(null);

  useEffect(() => {
    let cancelled = false;

    async function load() {
      try {
        const account = await accountApi.getAccount(accessToken, personId);
        if (!cancelled) {
          setState({ status: 'ready', account });
        }
      } catch (error) {
        if (!cancelled) {
          const reason = classifyAccountLoadError(error);
          if (reason === 'absent') {
            setState({ status: 'absent' });
          } else {
            setState({ status: 'error', reason });
          }
        }
      }
    }

    void load();
    return () => {
      cancelled = true;
    };
  }, [accessToken, accountApi, attempt, personId]);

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
    const label = t(PROFILE_LABEL_KEYS[profile]);
    void runMutation(
      () => accountApi.assignProfile(accessToken, personId, profile),
      { key: 'accounts.success.profileAssigned', params: { profile: label } },
      showAccount,
    );
  }

  function handleRemove(profile: ProfileCode) {
    const label = t(PROFILE_LABEL_KEYS[profile]);
    void runMutation(
      () => accountApi.removeProfile(accessToken, personId, profile),
      { key: 'accounts.success.profileRemoved', params: { profile: label } },
      showAccount,
    );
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
    if (pendingAction === 'deactivate') {
      handleDeactivate();
    } else if (pendingAction === 'revokeSessions') {
      handleRevokeSessions();
    } else if (pendingAction === 'deleteAccount') {
      handleDelete();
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
    content = (
      <p role="status" className="text-sm text-muted-foreground">
        {t('accounts.loading')}
      </p>
    );
  } else if (state.status === 'error') {
    content = (
      <div className="flex max-w-xl flex-col items-start gap-3 rounded-xl border border-border bg-card p-6 text-card-foreground">
        <p role="alert">{t(accountLoadErrorKey(state.reason))}</p>
        {state.reason === 'retryable' && (
          <button type="button" className={buttonVariants()} onClick={handleRetry}>
            {t('accounts.retry')}
          </button>
        )}
      </div>
    );
  } else {
    content = (
      <>
        {success !== null && (
          <p
            role="status"
            className="mb-4 rounded-md border-s-4 border-primary bg-secondary px-4 py-3 text-sm font-semibold text-foreground"
          >
            {t(success.key, success.params)}
          </p>
        )}
        {actionError !== null && (
          <p
            role="alert"
            className="rounded-md border-s-4 border-destructive bg-[var(--color-danger-surface)] px-4 py-3 text-sm text-destructive"
          >
            {t(actionError)}
          </p>
        )}
        {state.status === 'absent' ? (
          <InviteAccountForm submitting={submitting} onSubmit={handleInvite} />
        ) : (
          <AccountDetails
            account={state.account}
            busy={submitting}
            onResend={handleResend}
            onAssign={handleAssign}
            onRemove={handleRemove}
            onReactivate={handleReactivate}
            onRequestAction={handleRequestAction}
          />
        )}
      </>
    );
  }

  const dialog = pendingAction === null ? null : DIALOG_KEYS[pendingAction];

  return (
    <section className="mt-7 space-y-3" aria-labelledby={TITLE_ID}>
      <h3 id={TITLE_ID}>{t('accounts.title')}</h3>
      {content}
      {dialog !== null && (
        <ConfirmDialog
          title={t(dialog.title)}
          message={t(dialog.message)}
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
