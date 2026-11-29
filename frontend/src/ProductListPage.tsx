import { Alert, Badge, Container, Group, Loader, Pagination, Select, Table, Text, Title } from '@mantine/core'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect, useMemo } from 'react'
import { useLocation, useSearchParams } from 'react-router'
import { fetchJson, isBackendStarting, type ProductListResult } from './api'
import { type ListState, PAGE_SIZES, parseListParams, toSearchParams, updateList } from './listParams'

const dateFormat = new Intl.DateTimeFormat('pl-PL', { dateStyle: 'short', timeStyle: 'short' })
const numberFormat = new Intl.NumberFormat('pl-PL')

function ProductListPage() {
  // Jedyne źródło stanu listy: adres strony (FR-013). Odświeżenie i wysłany link dają ten sam widok.
  const [searchParams, setSearchParams] = useSearchParams()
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

  const apiQuery = toSearchParams(state).toString()
  const query = useQuery({
    queryKey: ['products', apiQuery],
    queryFn: ({ signal }) => fetchJson<ProductListResult>(`/api/products?${apiQuery}`, signal),
    placeholderData: keepPreviousData, // przy zmianie strony tabela nie „mruga”
    enabled: warnings.length === 0,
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
        <Title order={2}>Katalog produktów</Title>
        {result && <Text c="dimmed">{numberFormat.format(result.total)} produktów</Text>}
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
                <Table.Th>Nazwa</Table.Th>
                <Table.Th>EAN</Table.Th>
                <Table.Th>Kategoria</Table.Th>
                <Table.Th>Status</Table.Th>
                <Table.Th>Kompletność</Table.Th>
                <Table.Th>Zmodyfikowano</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {result.items.map((p) => (
                <Table.Tr key={p.id}>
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
