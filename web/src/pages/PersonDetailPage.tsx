import { useEffect, useState } from 'react';
import { Button } from '@/components/ui/button';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { PageHeader } from '@/components/patterns/page-header';
import type { UserAccountApi } from '../api/accounts';
import type { Person, PersonApi } from '../api/persons';
import { PersonAccountSection } from '../components/PersonAccountSection';
import { PersonAnonymizeSection } from '../components/PersonAnonymizeSection';
import { PersonLoadErrorPanel } from '../components/PersonLoadErrorPanel';
import { formatIsoDate } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import { classifyPersonLoadError, type PersonLoadErrorReason } from '../persons/errors';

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

export function PersonDetailPage({
  personApi,
  accountApi,
  accessToken,
  personId,
  onBack,
}: PersonDetailPageProps) {
  const { t } = useI18n();
  const [attempt, setAttempt] = useState(0);
  const [state, setState] = useState<DetailState>({ status: 'loading' });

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
        <PersonDetails person={person} />
        <PersonAccountSection
          accountApi={accountApi}
          accessToken={accessToken}
          personId={personId}
        />
        <PersonAnonymizeSection
          personApi={personApi}
          accessToken={accessToken}
          personId={personId}
          onAnonymized={(updated) => {
            setState({ status: 'ready', person: updated });
          }}
        />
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
