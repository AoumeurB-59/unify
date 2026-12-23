import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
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
import { useEffect, useState, type SubmitEvent } from 'react';
import {
  DEFAULT_PERSON_PAGE_SIZE,
  type Person,
  type PersonApi,
  type PersonPage,
  type PersonSearchParams,
} from '../api/persons';
import { PersonLoadErrorPanel } from '../components/PersonLoadErrorPanel';
import { formatIsoDate } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import { classifyPersonLoadError, type PersonLoadErrorReason } from '../persons/errors';

type ListState =
  | { status: 'loading' }
  | { status: 'ready'; data: PersonPage }
  | { status: 'error'; reason: PersonLoadErrorReason };

interface PersonsPageProps {
  personApi: PersonApi;
  accessToken: string;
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

  return (
    <>
      <Table>
        <TableCaption>{t('persons.tableCaption')}</TableCaption>
        <TableHeader>
          <TableRow>
            <TableHead scope="col">{t('persons.columnLastName')}</TableHead>
            <TableHead scope="col">{t('persons.columnFirstName')}</TableHead>
            <TableHead scope="col">{t('persons.columnBirthDate')}</TableHead>
            <TableHead scope="col">{t('persons.columnEmail')}</TableHead>
            <TableHead scope="col">{t('persons.columnPhone')}</TableHead>
            <TableHead scope="col">{t('persons.columnActions')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {data.items.map((person: Person) => (
            <TableRow key={person.id}>
              <TableCell>{person.lastName}</TableCell>
              <TableCell>{person.firstName}</TableCell>
              <TableCell>
                <bdi>{formatIsoDate(person.birthDate)}</bdi>
              </TableCell>
              <TableCell>
                <bdi>{person.email}</bdi>
              </TableCell>
              <TableCell>
                <bdi>{person.phone ?? t('persons.notProvided')}</bdi>
              </TableCell>
              <TableCell>
                <button
                  type="button"
                  className={buttonVariants({ variant: 'secondary' })}
                  onClick={() => {
                    onOpenPerson(person.id);
                  }}
                  aria-label={t('persons.openDetailFor', {
                    name: `${person.firstName} ${person.lastName}`,
                  })}
                >
                  {t('persons.openDetail')}
                </button>
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>

      <nav
        className="mt-4 flex flex-wrap items-center justify-between gap-3"
        aria-label={t('persons.paginationLabel')}
      >
        <button
          type="button"
          className={buttonVariants({ variant: 'secondary' })}
          onClick={onPreviousPage}
          disabled={data.page <= 0}
        >
          {t('persons.paginationPrevious')}
        </button>
        <p className="m-0 font-semibold text-muted-foreground">
          {t('persons.paginationStatus', {
            page: data.page + 1,
            totalPages: data.totalPages,
            total: data.totalElements,
          })}
        </p>
        <button
          type="button"
          className={buttonVariants({ variant: 'secondary' })}
          onClick={onNextPage}
          disabled={data.page >= data.totalPages - 1}
        >
          {t('persons.paginationNext')}
        </button>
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
    return (
      <p role="status" className="text-sm text-muted-foreground">
        {t('persons.loading')}
      </p>
    );
  }
  if (state.status === 'error') {
    return <PersonLoadErrorPanel reason={state.reason} scope="list" onRetry={onRetry} />;
  }
  if (state.data.items.length === 0) {
    return (
      <p className="text-sm text-muted-foreground">
        {t(query.length > 0 ? 'persons.emptySearch' : 'persons.empty')}
      </p>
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
  onOpenPerson,
  onCreatePerson,
}: PersonsPageProps) {
  const { t } = useI18n();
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
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h2>{t('persons.title')}</h2>
        <button type="button" className={buttonVariants()} onClick={onCreatePerson}>
          {t('persons.createButton')}
        </button>
      </div>

      <form
        className="mb-5 flex flex-wrap items-end gap-3 rounded-xl border border-border bg-card p-4"
        role="search"
        onSubmit={handleSearchSubmit}
      >
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="person-search">{t('persons.searchLabel')}</Label>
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
        <button type="submit" className={buttonVariants({ variant: 'secondary' })}>
          {t('persons.searchButton')}
        </button>
      </form>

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
