import { InfoIcon, SearchXIcon, UsersIcon } from 'lucide-react';
import { useEffect, useState, type SubmitEvent } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/ui/tooltip';
import { DataTable, type DataTableColumn } from '@/components/patterns/data-table';
import { EmptyState } from '@/components/patterns/empty-state';
import { FilterBar } from '@/components/patterns/filter-bar';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { PageHeader } from '@/components/patterns/page-header';
import {
  DEFAULT_PERSON_PAGE_SIZE,
  type Person,
  type PersonApi,
  type PersonPage,
  type PersonSearchParams,
} from '../api/persons';
import type { EffectivePermission } from '../api/profile';
import { PersonLoadErrorPanel } from '../components/PersonLoadErrorPanel';
import { formatIsoDate } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import { hasEffectivePermission } from '../permissions/effective';
import { classifyPersonLoadError, type PersonLoadErrorReason } from '../persons/errors';

type ListState =
  | { status: 'loading' }
  | { status: 'ready'; data: PersonPage }
  | { status: 'error'; reason: PersonLoadErrorReason };

interface PersonsPageProps {
  personApi: PersonApi;
  accessToken: string;
  effectivePermissions?: readonly EffectivePermission[];
  onOpenPerson: (personId: string) => void;
  onCreatePerson: () => void;
}

interface PersonsTableProps {
  data: PersonPage;
  onOpenPerson: (personId: string) => void;
  onPreviousPage: () => void;
  onNextPage: () => void;
}

function PersonsTable({ data, onOpenPerson, onPreviousPage, onNextPage }: PersonsTableProps) {
  const { t } = useI18n();

  const columns: readonly DataTableColumn<Person>[] = [
    {
      key: 'lastName',
      header: t('persons.columnLastName'),
      cell: (person) => person.lastName,
    },
    {
      key: 'firstName',
      header: t('persons.columnFirstName'),
      cell: (person) => person.firstName,
    },
    {
      key: 'birthDate',
      header: t('persons.columnBirthDate'),
      cell: (person) => <bdi className="tabular-nums">{formatIsoDate(person.birthDate)}</bdi>,
    },
    {
      key: 'email',
      header: t('persons.columnEmail'),
      cell: (person) => <bdi>{person.email}</bdi>,
    },
    {
      key: 'phone',
      header: t('persons.columnPhone'),
      cell: (person) => <bdi>{person.phone ?? t('persons.notProvided')}</bdi>,
    },
    {
      key: 'actions',
      header: t('persons.columnActions'),
      cell: (person) => (
        <Button
          type="button"
          variant="secondary"
          size="sm"
          onClick={() => {
            onOpenPerson(person.id);
          }}
          aria-label={t('persons.openDetailFor', {
            name: `${person.firstName} ${person.lastName}`,
          })}
        >
          {t('persons.openDetail')}
        </Button>
      ),
    },
  ];

  return (
    <>
      <DataTable
        caption={t('persons.tableCaption')}
        columns={columns}
        rows={data.items}
        getRowKey={(person) => person.id}
      />

      <nav
        className="flex flex-wrap items-center justify-between gap-3"
        aria-label={t('persons.paginationLabel')}
      >
        <Button type="button" variant="outline" onClick={onPreviousPage} disabled={data.page <= 0}>
          {t('persons.paginationPrevious')}
        </Button>
        <p className="m-0 text-sm font-semibold text-muted-foreground tabular-nums">
          <bdi>
            {t('persons.paginationStatus', {
              page: data.page + 1,
              totalPages: data.totalPages,
              total: data.totalElements,
            })}
          </bdi>
        </p>
        <Button
          type="button"
          variant="outline"
          onClick={onNextPage}
          disabled={data.page >= data.totalPages - 1}
        >
          {t('persons.paginationNext')}
        </Button>
      </nav>
    </>
  );
}

interface PersonsContentProps {
  state: ListState;
  query: string;
  onOpenPerson: (personId: string) => void;
  onRetry: () => void;
  onPreviousPage: () => void;
  onNextPage: () => void;
}

function PersonsContent({
  state,
  query,
  onOpenPerson,
  onRetry,
  onPreviousPage,
  onNextPage,
}: PersonsContentProps) {
  const { t } = useI18n();

  if (state.status === 'loading') {
    return <LoadingSkeleton label={t('persons.loading')} variant="table" rows={5} />;
  }
  if (state.status === 'error') {
    return <PersonLoadErrorPanel reason={state.reason} scope="list" onRetry={onRetry} />;
  }
  if (state.data.items.length === 0) {
    const isSearch = query.length > 0;
    return (
      <EmptyState
        icon={isSearch ? <SearchXIcon /> : <UsersIcon />}
        title={t(isSearch ? 'persons.emptySearch' : 'persons.empty')}
      />
    );
  }
  return (
    <PersonsTable
      data={state.data}
      onOpenPerson={onOpenPerson}
      onPreviousPage={onPreviousPage}
      onNextPage={onNextPage}
    />
  );
}

export function PersonsPage({
  personApi,
  accessToken,
  effectivePermissions,
  onOpenPerson,
  onCreatePerson,
}: PersonsPageProps) {
  const { t } = useI18n();
  const canCreate =
    effectivePermissions === undefined ||
    hasEffectivePermission(effectivePermissions, 'person', 'person', 'CREATE');
  const [searchInput, setSearchInput] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const [attempt, setAttempt] = useState(0);
  const [state, setState] = useState<ListState>({ status: 'loading' });

  useEffect(() => {
    let cancelled = false;

    async function load() {
      try {
        const params: PersonSearchParams = { page, size: DEFAULT_PERSON_PAGE_SIZE };
        if (query.length > 0) {
          params.search = query;
        }
        const result = await personApi.listPersons(accessToken, params);
        if (!cancelled) {
          setState({ status: 'ready', data: result });
        }
      } catch (error) {
        if (!cancelled) {
          setState({ status: 'error', reason: classifyPersonLoadError(error) });
        }
      }
    }

    void load();
    return () => {
      cancelled = true;
    };
  }, [accessToken, attempt, page, personApi, query]);

  function handleSearchSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setState({ status: 'loading' });
    setQuery(searchInput.trim());
    setPage(0);
    setAttempt((value) => value + 1);
  }

  function handleRetry() {
    setState({ status: 'loading' });
    setAttempt((value) => value + 1);
  }

  function handlePreviousPage() {
    setState({ status: 'loading' });
    setPage((value) => Math.max(0, value - 1));
  }

  function handleNextPage() {
    setState({ status: 'loading' });
    setPage((value) => value + 1);
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('persons.title')}
        actions={
          canCreate ? (
            <Button type="button" onClick={onCreatePerson}>
              {t('persons.createButton')}
            </Button>
          ) : undefined
        }
      />

      <FilterBar
        label={t('persons.title')}
        actions={
          <Button type="submit" variant="secondary">
            {t('persons.searchButton')}
          </Button>
        }
        onSubmit={handleSearchSubmit}
      >
        <div className="flex flex-col gap-1.5">
          <div className="flex items-center gap-1">
            <Label htmlFor="person-search">{t('persons.searchLabel')}</Label>
            <TooltipProvider delayDuration={0}>
              <Tooltip>
                <TooltipTrigger asChild>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="-my-0.5 size-4 min-h-0 rounded-full p-0 text-muted-foreground hover:text-foreground"
                    aria-label={t('persons.searchHelpLabel')}
                  >
                    <InfoIcon className="size-4" aria-hidden="true" />
                  </Button>
                </TooltipTrigger>
                <TooltipContent className="max-w-56 text-xs leading-relaxed">
                  {t('persons.searchHint')}
                </TooltipContent>
              </Tooltip>
            </TooltipProvider>
          </div>
          <Input
            id="person-search"
            name="search"
            type="search"
            value={searchInput}
            placeholder={t('persons.searchPlaceholder')}
            onChange={(event) => {
              setSearchInput(event.target.value);
            }}
          />
        </div>
      </FilterBar>

      <PersonsContent
        state={state}
        query={query}
        onOpenPerson={onOpenPerson}
        onRetry={handleRetry}
        onPreviousPage={handlePreviousPage}
        onNextPage={handleNextPage}
      />
    </div>
  );
}
