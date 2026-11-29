import { Alert, Badge, Button, Container, Group, Loader, Pagination, Select, Table, Text, Title } from '@mantine/core'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router'
import {
  ApiError,
  type AttributeOption,
  type CategoryOption,
  fetchJson,
  isBackendStarting,
  type ProductListResult,
  type ValueOption,
} from './api'
import CategoryStatusFilters from './CategoryStatusFilters'
import DictionaryFilter from './DictionaryFilter'
import {
  type ListState,
  PAGE_SIZES,
  parseListParams,
  type SortDir,
  type SortField,
  toSearchParams,
  updateList,
} from './listParams'
import SearchBox from './SearchBox'
import SortableTh from './SortableTh'

const QUERY_ERRORS: Record<string, string> = {
  MIN_LENGTH_3: 'Wpisz co najmniej 3 znaki.',
  EAN_TOO_LONG: 'EAN ma 13 cyfr.',
}

function describeQueryError(code: string | undefined): string | undefined {
  return code ? (QUERY_ERRORS[code] ?? 'Nieprawidłowa fraza.') : undefined
}

const dateFormat = new Intl.DateTimeFormat('pl-PL', { dateStyle: 'short', timeStyle: 'short' })
const numberFormat = new Intl.NumberFormat('pl-PL')

function ProductListPage() {
  // Jedyne źródło stanu listy: adres strony (FR-013). Odświeżenie i wysłany link dają ten sam widok.
  const [searchParams, setSearchParams] = useSearchParams()
  const openPage = useNavigate()
  const location = useLocation()
  const { state, warnings } = useMemo(() => parseListParams(searchParams), [searchParams])
  // Informacja o pominiętych parametrach jedzie w stanie nawigacji razem z wyczyszczonym linkiem.
  const shownWarnings = useMemo<string[]>(
    () => (location.state as { warnings?: string[] } | null)?.warnings ?? [],
    [location.state],
  )

  // Nieprawidłowe parametry: wyczyść link (replace — bez nowego wpisu w historii) i pokaż informację.
  useEffect(() => {
    if (warnings.length > 0) {
      setSearchParams(toSearchParams(state), { replace: true, state: { warnings } })
    }
  }, [warnings, state, setSearchParams])

  /** Zmiana stanu listy; `replace` dla zmian „w trakcie” (np. wpisywanie frazy — FR-015). */
  const navigate = (patch: Partial<ListState>, replace = false) =>
    setSearchParams(toSearchParams(updateList(state, patch)), { replace })

  const sortBy = (sort: SortField, dir: SortDir) => navigate({ sort, dir })

  // Stabilna referencja — SearchBox woła ją z efektu. Rozpoczęcie i wyczyszczenie wyszukiwania to nowy
  // wpis w historii („wstecz” wraca do widoku sprzed wyszukiwania); poprawianie frazy go podmienia (FR-015).
  const currentQ = state.q
  const commitSearch = useCallback(
    (q: string | undefined) =>
      setSearchParams((current) => toSearchParams(updateList(parseListParams(current).state, { q })), {
        replace: currentQ !== undefined && q !== undefined,
      }),
    [setSearchParams, currentQ],
  )

  // Drzewo kategorii się nie zmienia (brak edycji) — pobierane raz na sesję.
  const categories = useQuery({
    queryKey: ['categories'],
    queryFn: ({ signal }) => fetchJson<CategoryOption[]>('/api/categories', signal),
    staleTime: Infinity,
  })
  const categoryUnknown =
    state.categoryId !== undefined &&
    categories.data !== undefined &&
    !categories.data.some((c) => c.id === state.categoryId)
  const categoryPending = state.categoryId !== undefined && categories.data === undefined

  // Kategoria z linku, której nie ma (FR-014) → pomiń ją z informacją, zamiast błędu 400.
  useEffect(() => {
    if (categoryUnknown) {
      setSearchParams(toSearchParams({ ...state, categoryId: undefined }), {
        replace: true,
        state: { warnings: ['Kategoria z linku nie istnieje — pominięto filtr kategorii.'] },
      })
    }
  }, [categoryUnknown, state, setSearchParams])

  const attributes = useQuery({
    queryKey: ['attributes'],
    queryFn: ({ signal }) => fetchJson<AttributeOption[]>('/api/attributes?type=DICTIONARY', signal),
    staleTime: Infinity,
  })
  // Para (atrybut, wartość) z linku: etykieta do pola i sprawdzenie, czy wartość należy do słownika atrybutu.
  const hasDictionaryFilter = state.attributeId !== undefined && state.valueId !== undefined
  const dictionaryValue = useQuery({
    queryKey: ['dictionaryValue', state.attributeId, state.valueId],
    queryFn: ({ signal }) =>
      fetchJson<ValueOption>(`/api/attributes/${state.attributeId}/values/${state.valueId}`, signal),
    enabled: hasDictionaryFilter,
    staleTime: Infinity,
    retry: (_count, error) => isBackendStarting(error),
  })
  const dictionaryInvalid = hasDictionaryFilter && dictionaryValue.isError && !isBackendStarting(dictionaryValue.error)

  useEffect(() => {
    if (dictionaryInvalid) {
      setSearchParams(toSearchParams({ ...state, attributeId: undefined, valueId: undefined }), {
        replace: true,
        state: { warnings: ['Wartość słownika z linku nie pasuje do atrybutu — pominięto filtr słownikowy.'] },
      })
    }
  }, [dictionaryInvalid, state, setSearchParams])

  const apiQuery = toSearchParams(state).toString()
  const query = useQuery({
    queryKey: ['products', apiQuery],
    queryFn: ({ signal }) => fetchJson<ProductListResult>(`/api/products?${apiQuery}`, signal),
    placeholderData: keepPreviousData, // przy zmianie strony tabela nie „mruga”
    enabled:
      warnings.length === 0 &&
      !categoryUnknown &&
      !categoryPending &&
      (!hasDictionaryFilter || dictionaryValue.isSuccess),
  })

  const result = query.data
  const pages = result ? Math.max(1, Math.ceil(result.total / result.size)) : 1

  // Strona poza zakresem (np. z linku sprzed zmian danych) → ostatnia istniejąca strona.
  useEffect(() => {
    if (result && !query.isPlaceholderData && result.items.length === 0 && result.total > 0 && state.page > pages) {
      setSearchParams(toSearchParams({ ...state, page: pages }), {
        replace: true,
        state: { warnings: [...shownWarnings, `Strona ${state.page} nie istnieje — pokazano ostatnią (${pages}).`] },
      })
    }
  }, [result, query.isPlaceholderData, state, pages, setSearchParams, shownWarnings])

  const backendStarting = query.isPending && query.failureCount > 0 && isBackendStarting(query.failureReason)

  return (
    <Container size="xl" py="md">
      <Group justify="space-between" mb="md">
        <Group>
          <Title order={2}>Katalog produktów</Title>
          <Button size="xs" onClick={() => openPage("/products/new")}>
            + Nowy produkt
          </Button>
        </Group>
        {result && <Text c="dimmed">{numberFormat.format(result.total)} produktów</Text>}
      </Group>

      <Group align="flex-start" mb="md">
        <SearchBox
          value={state.q}
          onCommit={commitSearch}
          serverError={query.error instanceof ApiError ? describeQueryError(query.error.errors.q) : undefined}
        />
        <CategoryStatusFilters
          categories={categories.data}
          categoryId={state.categoryId}
          status={state.status}
          onCategory={(categoryId) => navigate({ categoryId })}
          onStatus={(status) => navigate({ status })}
        />
        <DictionaryFilter
          attributes={attributes.data}
          attributeId={state.attributeId}
          valueId={state.valueId}
          valueLabel={dictionaryValue.data?.value}
          onChange={(filter) => navigate({ attributeId: filter?.attributeId, valueId: filter?.valueId })}
        />
      </Group>

      {shownWarnings.length > 0 && (
        <Alert
          color="yellow"
          mb="md"
          withCloseButton
          onClose={() => setSearchParams(searchParams, { replace: true, state: null })}
        >
          {shownWarnings.map((w) => (
            <div key={w}>{w}</div>
          ))}
        </Alert>
      )}
      {backendStarting && <Alert color="blue" mb="md">Trwa ładowanie danych…</Alert>}
      {query.isError && !backendStarting && (
        <Alert color="red" mb="md">Nie udało się pobrać listy produktów.</Alert>
      )}
      {query.isPending && !backendStarting && <Loader />}

      {result && (
        <>
          <Table striped highlightOnHover verticalSpacing="xs">
            <Table.Thead>
              <Table.Tr>
                <SortableTh field="name" label="Nazwa" sort={state.sort} dir={state.dir} onSort={sortBy} />
                <Table.Th>EAN</Table.Th>
                <Table.Th>Kategoria</Table.Th>
                <Table.Th>Status</Table.Th>
                <Table.Th>Kompletność</Table.Th>
                <SortableTh field="modifiedAt" label="Zmodyfikowano" sort={state.sort} dir={state.dir} onSort={sortBy} />
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {result.items.map((p) => (
                <Table.Tr key={p.id} onClick={() => openPage(`/products/${p.id}`)} style={{ cursor: 'pointer' }}>
                  <Table.Td>{p.name}</Table.Td>
                  <Table.Td ff="monospace">{p.ean}</Table.Td>
                  <Table.Td>{p.categoryPath}</Table.Td>
                  <Table.Td>
                    <Badge color={p.status === 'ACTIVE' ? 'green' : 'gray'} variant="light">
                      {p.status}
                    </Badge>
                  </Table.Td>
                  <Table.Td c={p.requiredFilled < p.requiredTotal ? 'orange' : undefined}>
                    {p.requiredFilled}/{p.requiredTotal}
                  </Table.Td>
                  <Table.Td>{dateFormat.format(new Date(p.modifiedAt))}</Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>

          {result.total === 0 && (
            <Text ta="center" c="dimmed" py="xl">
              Brak produktów spełniających filtry.
            </Text>
          )}

          <Group justify="space-between" mt="md">
            <Pagination total={pages} value={Math.min(state.page, pages)} onChange={(page) => navigate({ page })} withEdges />
            <Select
              w={110}
              data={PAGE_SIZES.map(String)}
              value={String(state.size)}
              onChange={(value) => navigate({ size: Number(value) })}
              allowDeselect={false}
              aria-label="Rozmiar strony"
            />
          </Group>
        </>
      )}
    </Container>
  )
}

export default ProductListPage
