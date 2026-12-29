import { useEffect, useState } from 'react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { PageHeader } from '@/components/patterns/page-header';
import type { UserAccountApi } from '../api/accounts';
import type { Person, PersonApi } from '../api/persons';
import type { Permission, PermissionMatrixApi } from '../api/permissions';
import type { EffectivePermission, ProfileApi, ProfileCode } from '../api/profile';
import { PersonAccountSection } from '../components/PersonAccountSection';
import { PersonAnonymizeSection } from '../components/PersonAnonymizeSection';
import { PersonEditableForm, type EditablePersonUpdate } from '../components/PersonEditableForm';
import { PersonEmailSection } from '../components/PersonEmailSection';
import { PersonLoadErrorPanel } from '../components/PersonLoadErrorPanel';
import { formatIsoDate } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import { hasEffectivePermission } from '../permissions/effective';
import {
  classifyPersonLoadError,
  mapUpdatePersonError,
  type PersonLoadErrorReason,
} from '../persons/errors';

type DetailState =
  | { status: 'loading' }
  | { status: 'ready'; person: Person }
  | { status: 'error'; reason: PersonLoadErrorReason };

interface PersonDetailPageProps {
  personApi: PersonApi;
  accountApi: UserAccountApi;
  accessToken: string;
  personId: string;
  onBack: () => void;
  canUpdate?: boolean;
  effectivePermissions?: readonly EffectivePermission[];
  permissionApi?: PermissionMatrixApi;
  profileApi?: ProfileApi;
  profiles?: readonly ProfileCode[];
}

function isPersonUpdatePermission(permission: Permission): boolean {
  return (
    permission.module === 'person' &&
    permission.feature === 'person' &&
    permission.action === 'UPDATE'
  );
}

function resolveCanManage(
  effectivePermissions: readonly EffectivePermission[] | undefined,
  permissionApi: PermissionMatrixApi | undefined,
  profileKey: string,
  matrixAllowsUpdate: boolean | null,
  canUpdate: boolean,
): boolean {
  if (effectivePermissions !== undefined) {
    return hasEffectivePermission(effectivePermissions, 'person', 'person', 'UPDATE');
  }
  if (permissionApi === undefined || profileKey === '') {
    return canUpdate;
  }
  return matrixAllowsUpdate ?? canUpdate;
}

function resolveCanAnonymize(
  effectivePermissions: readonly EffectivePermission[] | undefined,
): boolean {
  if (effectivePermissions === undefined) {
    return true;
  }
  return hasEffectivePermission(effectivePermissions, 'person', 'person', 'DELETE');
}

function PersonDetails({ person }: { person: Person }) {
  const { t } = useI18n();
  return (
    <dl className="grid grid-cols-[minmax(7rem,max-content)_minmax(0,1fr)] gap-x-6 gap-y-3 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm">
      <dt className="text-sm font-medium text-muted-foreground">{t('persons.lastName')}</dt>
      <dd className="m-0 text-foreground">{person.lastName}</dd>
      <dt className="text-sm font-medium text-muted-foreground">{t('persons.firstName')}</dt>
      <dd className="m-0 text-foreground">{person.firstName}</dd>
      <dt className="text-sm font-medium text-muted-foreground">{t('persons.birthDate')}</dt>
      <dd className="m-0 text-foreground tabular-nums">
        <bdi>{formatIsoDate(person.birthDate)}</bdi>
      </dd>
      <dt className="text-sm font-medium text-muted-foreground">{t('persons.email')}</dt>
      <dd className="m-0 break-all text-foreground">
        <bdi>{person.email}</bdi>
      </dd>
      <dt className="text-sm font-medium text-muted-foreground">{t('persons.phone')}</dt>
      <dd className="m-0 text-foreground">
        <bdi>{person.phone ?? t('persons.notProvided')}</bdi>
      </dd>
    </dl>
  );
}

interface PersonIdentitySectionProps {
  person: Person;
  personApi: PersonApi;
  accessToken: string;
  personId: string;
  onUpdated: (person: Person) => void;
  canManage: boolean;
}

function PersonIdentitySection({
  person,
  personApi,
  accessToken,
  personId,
  onUpdated,
  canManage,
}: PersonIdentitySectionProps) {
  const { t } = useI18n();
  const [editing, setEditing] = useState(false);
  const [success, setSuccess] = useState(false);

  function startEditing() {
    setSuccess(false);
    setEditing(true);
  }

  function cancelEditing() {
    setEditing(false);
  }

  async function savePerson(update: EditablePersonUpdate) {
    const updated = await personApi.updatePerson(accessToken, personId, update);
    setEditing(false);
    setSuccess(true);
    onUpdated(updated);
  }

  return (
    <section className="space-y-4">
      {success && (
        <Alert variant="success" role="status">
          <AlertDescription>{t('persons.success.updated')}</AlertDescription>
        </Alert>
      )}
      {canManage && editing ? (
        <>
          <dl className="grid grid-cols-[minmax(7rem,max-content)_minmax(0,1fr)] gap-x-6 gap-y-3 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm">
            <dt className="text-sm font-medium text-muted-foreground">{t('persons.email')}</dt>
            <dd className="m-0 break-all text-foreground">
              <bdi>{person.email}</bdi>
            </dd>
          </dl>
          <p className="m-0 text-sm text-muted-foreground">{t('persons.readOnlyHint')}</p>
          <PersonEditableForm
            initialValues={{
              lastName: person.lastName,
              firstName: person.firstName,
              birthDate: person.birthDate,
              phone: person.phone ?? '',
            }}
            formLabel={t('persons.editFormLabel')}
            saveLabel={t('persons.save')}
            savingLabel={t('persons.saving')}
            mapError={mapUpdatePersonError}
            onSubmit={savePerson}
            onCancel={cancelEditing}
          />
        </>
      ) : (
        <>
          <PersonDetails person={person} />
          {canManage && (
            <div>
              <Button type="button" variant="secondary" onClick={startEditing}>
                {t('persons.editButton')}
              </Button>
            </div>
          )}
        </>
      )}
    </section>
  );
}

export function PersonDetailPage({
  personApi,
  accountApi,
  accessToken,
  personId,
  onBack,
  canUpdate = true,
  effectivePermissions,
  permissionApi,
  profileApi,
  profiles,
}: PersonDetailPageProps) {
  const { t } = useI18n();
  const [attempt, setAttempt] = useState(0);
  const [state, setState] = useState<DetailState>({ status: 'loading' });
  const [matrixAllowsUpdate, setMatrixAllowsUpdate] = useState<boolean | null>(null);
  const profileKey = profiles?.join(',') ?? '';
  const hasEffectivePermissions = effectivePermissions !== undefined;

  useEffect(() => {
    let cancelled = false;

    async function load() {
      try {
        const person = await personApi.getPerson(accessToken, personId);
        if (!cancelled) {
          setState({ status: 'ready', person });
        }
      } catch (error) {
        if (!cancelled) {
          setState({
            status: 'error',
            reason: classifyPersonLoadError(error, { invalidRequestAsNotFound: true }),
          });
        }
      }
    }

    void load();
    return () => {
      cancelled = true;
    };
  }, [accessToken, attempt, personApi, personId]);

  useEffect(() => {
    if (permissionApi === undefined || hasEffectivePermissions || profileKey === '') {
      return;
    }
    const api = permissionApi;
    let cancelled = false;
    const accountProfiles = profileKey.split(',');

    async function loadPermissions() {
      try {
        const matrix = await api.getMatrix(accessToken);
        const allowed = matrix.profiles
          .filter((profile) => accountProfiles.includes(profile.profile))
          .some((profile) => profile.effectivePermissions.some(isPersonUpdatePermission));
        if (!cancelled) {
          setMatrixAllowsUpdate(allowed);
        }
      } catch {
        if (!cancelled) {
          setMatrixAllowsUpdate(null);
        }
      }
    }

    void loadPermissions();
    return () => {
      cancelled = true;
    };
  }, [accessToken, hasEffectivePermissions, permissionApi, profileKey]);

  const canManage = resolveCanManage(
    effectivePermissions,
    permissionApi,
    profileKey,
    matrixAllowsUpdate,
    canUpdate,
  );
  const canAnonymize = resolveCanAnonymize(effectivePermissions);

  function handleRetry() {
    setState({ status: 'loading' });
    setAttempt((value) => value + 1);
  }

  let content;
  if (state.status === 'loading') {
    content = <LoadingSkeleton label={t('persons.detailLoading')} variant="list" rows={3} />;
  } else if (state.status === 'error') {
    content = <PersonLoadErrorPanel reason={state.reason} scope="detail" onRetry={handleRetry} />;
  } else {
    const person = state.person;
    content = (
      <>
        <PersonIdentitySection
          person={person}
          personApi={personApi}
          accessToken={accessToken}
          personId={personId}
          canManage={canManage}
          onUpdated={(updated) => {
            setState({ status: 'ready', person: updated });
          }}
        />
        <PersonEmailSection
          person={person}
          personApi={personApi}
          accessToken={accessToken}
          canManage={canManage}
          onPersonUpdated={(updated) => {
            setState({ status: 'ready', person: updated });
          }}
        />
        {profileApi !== undefined && (
          <PersonAccountSection
            accountApi={accountApi}
            profileApi={profileApi}
            accessToken={accessToken}
            personId={personId}
            effectivePermissions={effectivePermissions}
          />
        )}
        {canAnonymize && (
          <PersonAnonymizeSection
            personApi={personApi}
            accessToken={accessToken}
            personId={personId}
            onAnonymized={(updated) => {
              setState({ status: 'ready', person: updated });
            }}
          />
        )}
      </>
    );
  }

  return (
    <div className="space-y-8">
      <PageHeader
        title={t('persons.detailTitle')}
        actions={
          <Button type="button" variant="secondary" onClick={onBack}>
            {t('persons.backToList')}
          </Button>
        }
      />
      {content}
    </div>
  );
}
