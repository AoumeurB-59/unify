import { Alert, AlertDescription } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Checkbox } from '@/components/ui/checkbox';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { SelectNative } from '@/components/ui/select-native';
import {
  Table,
  TableBody,
  TableCaption,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table';
import { Textarea } from '@/components/ui/textarea';
import { EmptyState } from '@/components/patterns/empty-state';
import { ErrorPanel } from '@/components/patterns/error-panel';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { PageHeader } from '@/components/patterns/page-header';
import { ConfirmDialog } from '@/components/ConfirmDialog';
import { ProfileBadge } from '@/components/ProfileBadges';
import { IdCardIcon } from 'lucide-react';
import { useEffect, useId, useState, type ChangeEvent, type SubmitEvent } from 'react';
import {
  PROFILE_COLORS,
  ProfileApiError,
  type ProfileApi,
  type ProfileCatalogEntry,
  type ProfileColor,
  type ProfileInput,
} from '../api/profile';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey, TranslationParams } from '../i18n/translations';
import { profileDisplayName } from '../profiles/metadata';
import {
  classifyProfileLoadError,
  mapProfileMutationError,
  profileFieldErrors,
  profileLoadErrorKey,
  type ProfileFieldErrors,
  type ProfileLoadErrorReason,
} from '../profiles/errors';
import {
  validateProfileForm,
  toProfileInput,
  type ProfileFormValues,
} from '../profiles/validation';

const COLOR_KEYS: Record<ProfileColor, TranslationKey> = {
  neutral: 'profiles.color.neutral',
  primary: 'profiles.color.primary',
  info: 'profiles.color.info',
  success: 'profiles.color.success',
  warning: 'profiles.color.warning',
  danger: 'profiles.color.danger',
};

type ProfilesState =
  | { status: 'loading' }
  | { status: 'ready'; profiles: ProfileCatalogEntry[] }
  | { status: 'error'; reason: ProfileLoadErrorReason };

type FormMode = { kind: 'create' } | { kind: 'edit'; profile: ProfileCatalogEntry };

interface Feedback {
  key: TranslationKey;
  params?: TranslationParams;
}

export interface ProfilesPageProps {
  profileApi: ProfileApi;
  accessToken: string;
  canCreate: boolean;
  canUpdate: boolean;
  canDelete: boolean;
}

const EMPTY_VALUES: ProfileFormValues = {
  nameFr: '',
  nameAr: '',
  nameEn: '',
  descriptionFr: '',
  descriptionAr: '',
  descriptionEn: '',
  color: 'neutral',
  mfaRequired: true,
};

function valuesFromProfile(profile: ProfileCatalogEntry): ProfileFormValues {
  return {
    nameFr: profile.nameFr,
    nameAr: profile.nameAr,
    nameEn: profile.nameEn,
    descriptionFr: profile.descriptionFr ?? '',
    descriptionAr: profile.descriptionAr ?? '',
    descriptionEn: profile.descriptionEn ?? '',
    color: profile.color,
    mfaRequired: profile.mfaRequired,
  };
}

interface ProfileTextFieldProps {
  id: string;
  label: string;
  value: string;
  error?: TranslationKey;
  multiline?: boolean;
  onChange: (value: string) => void;
}

function ProfileTextField({
  id,
  label,
  value,
  error,
  multiline = false,
  onChange,
}: ProfileTextFieldProps) {
  const { t } = useI18n();
  const errorId = `${id}-error`;
  const sharedProps = {
    id,
    value,
    'aria-invalid': error !== undefined ? true : undefined,
    'aria-describedby': error !== undefined ? errorId : undefined,
    onChange: (event: ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => {
      onChange(event.target.value);
    },
  };
  return (
    <div className="flex flex-col gap-1.5">
      <Label htmlFor={id}>{label}</Label>
      {multiline ? <Textarea {...sharedProps} rows={3} /> : <Input {...sharedProps} />}
      {error !== undefined && (
        <p id={errorId} className="m-0 text-sm text-destructive">
          {t(error)}
        </p>
      )}
    </div>
  );
}

interface ProfileFormProps {
  profile: ProfileCatalogEntry | null;
  submitting: boolean;
  serverErrors: ProfileFieldErrors;
  globalError: TranslationKey | null;
  onSubmit: (input: ProfileInput) => void;
  onFieldChange: () => void;
  onCancel: () => void;
}

function ProfileForm({
  profile,
  submitting,
  serverErrors,
  globalError,
  onSubmit,
  onFieldChange,
  onCancel,
}: ProfileFormProps) {
  const { t } = useI18n();
  const idPrefix = useId();
  const titleId = `${idPrefix}-title`;
  const [values, setValues] = useState<ProfileFormValues>(() =>
    profile === null ? EMPTY_VALUES : valuesFromProfile(profile),
  );
  const [localErrors, setLocalErrors] = useState<ProfileFieldErrors>({});
  const errors: ProfileFieldErrors = { ...localErrors, ...serverErrors };

  function updateField<K extends keyof ProfileFormValues>(field: K, value: ProfileFormValues[K]) {
    setValues((current) => ({ ...current, [field]: value }));
    setLocalErrors({});
    onFieldChange();
  }

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const validation = validateProfileForm(values);
    if (Object.keys(validation).length > 0) {
      setLocalErrors(validation);
      return;
    }
    setLocalErrors({});
    onSubmit(toProfileInput(values));
  }

  const fieldId = (name: string) => `${idPrefix}-${name}`;

  return (
    <form
      noValidate
      aria-labelledby={titleId}
      onSubmit={handleSubmit}
      className="flex flex-col gap-4 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm sm:p-6"
    >
      <h3 id={titleId} className="m-0">
        {t(profile === null ? 'profiles.form.createTitle' : 'profiles.form.editTitle')}
      </h3>
      {globalError !== null && (
        <Alert variant="danger" role="alert">
          <AlertDescription>{t(globalError)}</AlertDescription>
        </Alert>
      )}
      {profile !== null && (
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={fieldId('code')}>{t('profiles.form.codeReadOnly')}</Label>
          <Input
            id={fieldId('code')}
            value={profile.code}
            readOnly
            aria-describedby={fieldId('code-hint')}
          />
          <p id={fieldId('code-hint')} className="m-0 text-sm text-muted-foreground">
            {t('profiles.form.codeHint')}
          </p>
        </div>
      )}
      <div className="grid gap-4 md:grid-cols-3">
        <ProfileTextField
          id={fieldId('nameFr')}
          label={t('profiles.form.nameFr')}
          value={values.nameFr}
          error={errors.nameFr}
          onChange={(value) => {
            updateField('nameFr', value);
          }}
        />
        <ProfileTextField
          id={fieldId('nameAr')}
          label={t('profiles.form.nameAr')}
          value={values.nameAr}
          error={errors.nameAr}
          onChange={(value) => {
            updateField('nameAr', value);
          }}
        />
        <ProfileTextField
          id={fieldId('nameEn')}
          label={t('profiles.form.nameEn')}
          value={values.nameEn}
          error={errors.nameEn}
          onChange={(value) => {
            updateField('nameEn', value);
          }}
        />
      </div>
      <div className="grid gap-4 md:grid-cols-3">
        <ProfileTextField
          id={fieldId('descriptionFr')}
          label={t('profiles.form.descriptionFr')}
          value={values.descriptionFr}
          error={errors.descriptionFr}
          multiline
          onChange={(value) => {
            updateField('descriptionFr', value);
          }}
        />
        <ProfileTextField
          id={fieldId('descriptionAr')}
          label={t('profiles.form.descriptionAr')}
          value={values.descriptionAr}
          error={errors.descriptionAr}
          multiline
          onChange={(value) => {
            updateField('descriptionAr', value);
          }}
        />
        <ProfileTextField
          id={fieldId('descriptionEn')}
          label={t('profiles.form.descriptionEn')}
          value={values.descriptionEn}
          error={errors.descriptionEn}
          multiline
          onChange={(value) => {
            updateField('descriptionEn', value);
          }}
        />
      </div>
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end">
        <div className="flex min-w-48 flex-col gap-1.5">
          <Label htmlFor={fieldId('color')}>{t('profiles.form.color')}</Label>
          <SelectNative
            id={fieldId('color')}
            value={values.color}
            aria-invalid={errors.color !== undefined ? true : undefined}
            aria-describedby={errors.color !== undefined ? fieldId('color-error') : undefined}
            onChange={(event) => {
              updateField('color', event.target.value as ProfileColor);
            }}
          >
            {PROFILE_COLORS.map((color) => (
              <option key={color} value={color}>
                {t(COLOR_KEYS[color])}
              </option>
            ))}
          </SelectNative>
          {errors.color !== undefined && (
            <p id={fieldId('color-error')} className="m-0 text-sm text-destructive">
              {t(errors.color)}
            </p>
          )}
        </div>
        <Label className="flex min-h-11 w-fit cursor-pointer items-center gap-2 font-normal text-foreground">
          <Checkbox
            id={fieldId('mfaRequired')}
            checked={values.mfaRequired}
            onChange={(event) => {
              updateField('mfaRequired', event.target.checked);
            }}
          />
          <span>{t('profiles.form.mfaRequired')}</span>
        </Label>
      </div>
      <div className="flex flex-wrap gap-3">
        <Button type="submit" disabled={submitting}>
          {t(
            submitting
              ? 'profiles.form.saving'
              : profile === null
                ? 'profiles.form.submitCreate'
                : 'profiles.form.submitUpdate',
          )}
        </Button>
        <Button type="button" variant="secondary" disabled={submitting} onClick={onCancel}>
          {t('profiles.form.cancel')}
        </Button>
      </div>
    </form>
  );
}

interface ProfileActionsProps {
  profile: ProfileCatalogEntry;
  canUpdate: boolean;
  canDelete: boolean;
  onEdit: () => void;
  onDelete: () => void;
}

function ProfileActions({ profile, canUpdate, canDelete, onEdit, onDelete }: ProfileActionsProps) {
  const { t, language } = useI18n();
  const profileName = profileDisplayName(profile, profile.code, language);
  if (profile.immutable) {
    return <span className="text-sm text-muted-foreground">{t('profiles.readOnly')}</span>;
  }
  const deleteBlocked = profile.accountCount > 0;
  const hintId = `profile-delete-hint-${profile.code}`;
  const showDelete = canDelete && !profile.builtIn;
  return (
    <div className="flex flex-wrap items-center gap-2">
      {canUpdate && (
        <Button
          type="button"
          variant="secondary"
          size="sm"
          aria-label={t('profiles.editActionFor', { profile: profileName })}
          onClick={onEdit}
        >
          {t('profiles.editAction')}
        </Button>
      )}
      {showDelete && (
        <Button
          type="button"
          variant="destructive"
          size="sm"
          aria-label={t('profiles.deleteActionFor', { profile: profileName })}
          disabled={deleteBlocked}
          aria-describedby={deleteBlocked ? hintId : undefined}
          onClick={onDelete}
        >
          {t('profiles.deleteAction')}
        </Button>
      )}
      {showDelete && deleteBlocked && (
        <p id={hintId} className="m-0 basis-full text-sm text-muted-foreground">
          {t('profiles.deleteDisabledHint', { count: profile.accountCount })}
        </p>
      )}
    </div>
  );
}

interface ProfilesTableProps {
  profiles: readonly ProfileCatalogEntry[];
  canUpdate: boolean;
  canDelete: boolean;
  onEdit: (profile: ProfileCatalogEntry) => void;
  onDelete: (profile: ProfileCatalogEntry) => void;
}

function ProfilesTable({ profiles, canUpdate, canDelete, onEdit, onDelete }: ProfilesTableProps) {
  const { t } = useI18n();
  if (profiles.length === 0) {
    return <EmptyState icon={<IdCardIcon />} title={t('profiles.empty')} />;
  }
  return (
    <Table>
      <TableCaption>{t('profiles.tableCaption')}</TableCaption>
      <TableHeader>
        <TableRow>
          <TableHead scope="col">{t('profiles.columnProfile')}</TableHead>
          <TableHead scope="col">{t('profiles.columnNames')}</TableHead>
          <TableHead scope="col">{t('profiles.columnColor')}</TableHead>
          <TableHead scope="col">{t('profiles.columnMfa')}</TableHead>
          <TableHead scope="col">{t('profiles.columnAccounts')}</TableHead>
          <TableHead scope="col">{t('profiles.columnActions')}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {profiles.map((profile) => (
          <TableRow key={profile.code}>
            <TableCell>
              <div className="flex flex-col items-start gap-1.5">
                <ProfileBadge code={profile.code} metadata={profile} />
                <code className="text-xs text-muted-foreground">{profile.code}</code>
                {profile.builtIn && <Badge variant="neutral">{t('profiles.badgeBuiltIn')}</Badge>}
              </div>
            </TableCell>
            <TableCell>
              <ul
                aria-label={`${t('profiles.namesLabel')} ${profile.code}`}
                className="m-0 flex list-none flex-col gap-0.5 p-0 text-sm"
              >
                <li>
                  <bdi>{profile.nameFr}</bdi>
                </li>
                <li>
                  <bdi>{profile.nameAr}</bdi>
                </li>
                <li>
                  <bdi>{profile.nameEn}</bdi>
                </li>
              </ul>
            </TableCell>
            <TableCell>{t(COLOR_KEYS[profile.color])}</TableCell>
            <TableCell>
              {t(profile.mfaRequired ? 'profiles.mfaRequired' : 'profiles.mfaNotRequired')}
            </TableCell>
            <TableCell className="tabular-nums">{profile.accountCount}</TableCell>
            <TableCell>
              <ProfileActions
                profile={profile}
                canUpdate={canUpdate}
                canDelete={canDelete}
                onEdit={() => {
                  onEdit(profile);
                }}
                onDelete={() => {
                  onDelete(profile);
                }}
              />
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

function ProfileAlerts({
  feedback,
  actionError,
}: {
  feedback: Feedback | null;
  actionError: TranslationKey | null;
}) {
  const { t } = useI18n();
  return (
    <>
      {feedback !== null && (
        <Alert variant="success" role="status">
          <AlertDescription>{t(feedback.key, feedback.params)}</AlertDescription>
        </Alert>
      )}
      {actionError !== null && (
        <Alert variant="danger" role="alert">
          <AlertDescription>{t(actionError)}</AlertDescription>
        </Alert>
      )}
    </>
  );
}

interface ProfileFormPanelProps {
  form: FormMode | null;
  submitting: boolean;
  serverErrors: ProfileFieldErrors;
  globalError: TranslationKey | null;
  onSubmit: (input: ProfileInput) => void;
  onFieldChange: () => void;
  onCancel: () => void;
}

function ProfileFormPanel({
  form,
  submitting,
  serverErrors,
  globalError,
  onSubmit,
  onFieldChange,
  onCancel,
}: ProfileFormPanelProps) {
  if (form === null) {
    return null;
  }
  const profile = form.kind === 'edit' ? form.profile : null;
  return (
    <ProfileForm
      key={profile === null ? 'create' : profile.code}
      profile={profile}
      submitting={submitting}
      serverErrors={serverErrors}
      globalError={globalError}
      onSubmit={onSubmit}
      onFieldChange={onFieldChange}
      onCancel={onCancel}
    />
  );
}

interface ProfilesContentProps {
  state: ProfilesState;
  retry: () => void;
  feedback: Feedback | null;
  actionError: TranslationKey | null;
  form: FormMode | null;
  formSubmitting: boolean;
  serverErrors: ProfileFieldErrors;
  formError: TranslationKey | null;
  onSubmit: (input: ProfileInput) => void;
  onFieldChange: () => void;
  onCancelForm: () => void;
  canUpdate: boolean;
  canDelete: boolean;
  onEdit: (profile: ProfileCatalogEntry) => void;
  onDelete: (profile: ProfileCatalogEntry) => void;
}

function ProfilesContent({
  state,
  retry,
  feedback,
  actionError,
  form,
  formSubmitting,
  serverErrors,
  formError,
  onSubmit,
  onFieldChange,
  onCancelForm,
  canUpdate,
  canDelete,
  onEdit,
  onDelete,
}: ProfilesContentProps) {
  const { t } = useI18n();
  if (state.status === 'loading') {
    return <LoadingSkeleton label={t('profiles.loading')} variant="table" rows={4} />;
  }
  if (state.status === 'error') {
    const message = t(profileLoadErrorKey(state.reason));
    return state.reason === 'retryable' ? (
      <ErrorPanel message={message} onRetry={retry} retryLabel={t('profiles.retry')} />
    ) : (
      <ErrorPanel message={message} />
    );
  }
  return (
    <>
      <ProfileAlerts feedback={feedback} actionError={actionError} />
      <ProfileFormPanel
        form={form}
        submitting={formSubmitting}
        serverErrors={serverErrors}
        globalError={formError}
        onSubmit={onSubmit}
        onFieldChange={onFieldChange}
        onCancel={onCancelForm}
      />
      <ProfilesTable
        profiles={state.profiles}
        canUpdate={canUpdate}
        canDelete={canDelete}
        onEdit={onEdit}
        onDelete={onDelete}
      />
    </>
  );
}

interface ProfileDeleteDialogProps {
  profile: ProfileCatalogEntry | null;
  submitting: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

function ProfileDeleteDialog({
  profile,
  submitting,
  onConfirm,
  onCancel,
}: ProfileDeleteDialogProps) {
  const { t, language } = useI18n();
  if (profile === null) {
    return null;
  }
  return (
    <ConfirmDialog
      title={t('profiles.dialog.deleteTitle')}
      message={t('profiles.dialog.deleteMessage', {
        profile: profileDisplayName(profile, profile.code, language),
      })}
      confirmLabel={t('profiles.dialog.confirm')}
      cancelLabel={t('profiles.dialog.cancel')}
      submittingLabel={t('profiles.dialog.submitting')}
      submitting={submitting}
      onConfirm={onConfirm}
      onCancel={onCancel}
    />
  );
}

function ProfilesHeader({ canCreate, onCreate }: { canCreate: boolean; onCreate: () => void }) {
  const { t } = useI18n();
  return (
    <PageHeader
      title={t('profiles.title')}
      actions={
        canCreate ? (
          <Button type="button" onClick={onCreate}>
            {t('profiles.createAction')}
          </Button>
        ) : undefined
      }
    />
  );
}

export function ProfilesPage({
  profileApi,
  accessToken,
  canCreate,
  canUpdate,
  canDelete,
}: ProfilesPageProps) {
  const [state, setState] = useState<ProfilesState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  const [form, setForm] = useState<FormMode | null>(null);
  const [formSubmitting, setFormSubmitting] = useState(false);
  const [formFieldErrorsState, setFormFieldErrors] = useState<ProfileFieldErrors>({});
  const [formError, setFormError] = useState<TranslationKey | null>(null);
  const [pendingDelete, setPendingDelete] = useState<ProfileCatalogEntry | null>(null);
  const [deleteSubmitting, setDeleteSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<Feedback | null>(null);
  const [actionError, setActionError] = useState<TranslationKey | null>(null);

  useEffect(() => {
    let cancelled = false;

    async function load() {
      try {
        const profiles = await profileApi.listProfiles(accessToken);
        if (!cancelled) {
          setState({ status: 'ready', profiles });
        }
      } catch (error) {
        if (!cancelled) {
          setState({ status: 'error', reason: classifyProfileLoadError(error) });
        }
      }
    }

    void load();
    return () => {
      cancelled = true;
    };
  }, [accessToken, attempt, profileApi]);

  function openCreateForm() {
    setActionError(null);
    setFeedback(null);
    setFormFieldErrors({});
    setFormError(null);
    setForm({ kind: 'create' });
  }

  function openEditForm(profile: ProfileCatalogEntry) {
    setActionError(null);
    setFeedback(null);
    setFormFieldErrors({});
    setFormError(null);
    setForm({ kind: 'edit', profile });
  }

  function closeForm() {
    if (formSubmitting) {
      return;
    }
    setForm(null);
    setFormError(null);
    setFormFieldErrors({});
  }

  function replaceProfile(updated: ProfileCatalogEntry) {
    setState((current) =>
      current.status === 'ready'
        ? {
            status: 'ready',
            profiles: current.profiles.map((profile) =>
              profile.code === updated.code ? updated : profile,
            ),
          }
        : current,
    );
  }

  function appendProfile(created: ProfileCatalogEntry) {
    setState((current) =>
      current.status === 'ready'
        ? { status: 'ready', profiles: [...current.profiles, created] }
        : current,
    );
  }

  async function handleFormSubmit(input: ProfileInput) {
    if (form === null || formSubmitting) {
      return;
    }
    const mode = form;
    setFormSubmitting(true);
    setFormError(null);
    setFormFieldErrors({});
    try {
      if (mode.kind === 'create') {
        const created = await profileApi.createProfile(accessToken, input);
        appendProfile(created);
        setFeedback({ key: 'profiles.success.created' });
      } else {
        const updated = await profileApi.updateProfile(accessToken, mode.profile.code, input);
        replaceProfile(updated);
        setFeedback({ key: 'profiles.success.updated' });
      }
      setForm(null);
    } catch (error) {
      if (error instanceof ProfileApiError) {
        setFormFieldErrors(profileFieldErrors(error));
      }
      setFormError(mapProfileMutationError(error));
    } finally {
      setFormSubmitting(false);
    }
  }

  function requestDelete(profile: ProfileCatalogEntry) {
    setActionError(null);
    setFeedback(null);
    setPendingDelete(profile);
  }

  function cancelDelete() {
    if (!deleteSubmitting) {
      setPendingDelete(null);
    }
  }

  async function confirmDelete() {
    if (pendingDelete === null || deleteSubmitting) {
      return;
    }
    const target = pendingDelete;
    setDeleteSubmitting(true);
    setActionError(null);
    try {
      await profileApi.deleteProfile(accessToken, target.code);
      setState((current) =>
        current.status === 'ready'
          ? {
              status: 'ready',
              profiles: current.profiles.filter((profile) => profile.code !== target.code),
            }
          : current,
      );
      setFeedback({ key: 'profiles.success.deleted' });
    } catch (error) {
      setActionError(mapProfileMutationError(error));
    } finally {
      setDeleteSubmitting(false);
      setPendingDelete(null);
    }
  }

  function retry() {
    setState({ status: 'loading' });
    setAttempt((value) => value + 1);
  }

  return (
    <div className="space-y-6">
      <ProfilesHeader canCreate={canCreate} onCreate={openCreateForm} />
      <ProfilesContent
        state={state}
        retry={retry}
        feedback={feedback}
        actionError={actionError}
        form={form}
        formSubmitting={formSubmitting}
        serverErrors={formFieldErrorsState}
        formError={formError}
        onSubmit={(input) => {
          void handleFormSubmit(input);
        }}
        onFieldChange={() => {
          setFormFieldErrors({});
        }}
        onCancelForm={closeForm}
        canUpdate={canUpdate}
        canDelete={canDelete}
        onEdit={openEditForm}
        onDelete={requestDelete}
      />
      <ProfileDeleteDialog
        profile={pendingDelete}
        submitting={deleteSubmitting}
        onConfirm={() => {
          void confirmDelete();
        }}
        onCancel={cancelDelete}
      />
    </div>
  );
}
