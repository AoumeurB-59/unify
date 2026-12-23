import { buttonVariants } from '@/components/ui/button';
import { useEffect, useState } from 'react';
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
    <dl className="grid grid-cols-[minmax(9rem,max-content)_1fr] gap-x-5 gap-y-2 rounded-xl border border-border bg-card p-5">
      <dt>{t('persons.lastName')}</dt>
      <dd>{person.lastName}</dd>
      <dt>{t('persons.firstName')}</dt>
      <dd>{person.firstName}</dd>
      <dt>{t('persons.birthDate')}</dt>
      <dd>
        <bdi>{formatIsoDate(person.birthDate)}</bdi>
      </dd>
      <dt>{t('persons.email')}</dt>
      <dd>
        <bdi>{person.email}</bdi>
      </dd>
      <dt>{t('persons.phone')}</dt>
      <dd>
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
    content = (
      <p role="status" className="text-sm text-muted-foreground">
        {t('persons.detailLoading')}
      </p>
    );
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
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h2>{t('persons.detailTitle')}</h2>
        <button type="button" className={buttonVariants({ variant: 'secondary' })} onClick={onBack}>
          {t('persons.backToList')}
        </button>
      </div>
      {content}
    </div>
  );
}
