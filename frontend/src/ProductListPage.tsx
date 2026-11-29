import { Alert, Badge, Container, Group, Loader, Pagination, Select, Table, Text, Title } from '@mantine/core'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { fetchJson, isBackendStarting, type ProductListResult } from './api'

const PAGE_SIZES = ['25', '50', '100']

const dateFormat = new Intl.DateTimeFormat('pl-PL', { dateStyle: 'short', timeStyle: 'short' })
const numberFormat = new Intl.NumberFormat('pl-PL')

function ProductListPage() {
  // Stan lokalny tylko na etap US1 — w US6 cały stan przechodzi do adresu strony.
  const [page, setPage] = useState(1)
  const [size, setSize] = useState(50)

  const query = useQuery({
    queryKey: ['products', page, size],
    queryFn: ({ signal }) =>
      fetchJson<ProductListResult>(`/api/products?page=${page}&size=${size}`, signal),
    placeholderData: keepPreviousData, // przy zmianie strony tabela nie „mruga”
  })

  const result = query.data
  const pages = result ? Math.max(1, Math.ceil(result.total / result.size)) : 1
  const backendStarting = query.isPending && query.failureCount > 0 && isBackendStarting(query.failureReason)

  return (
    <Container size="xl" py="md">
      <Group justify="space-between" mb="md">
        <Title order={2}>Katalog produktów</Title>
        {result && <Text c="dimmed">{numberFormat.format(result.total)} produktów</Text>}
      </Group>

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

          {result.items.length === 0 && (
            <Text ta="center" c="dimmed" py="xl">
              Brak produktów spełniających filtry.
            </Text>
          )}

          <Group justify="space-between" mt="md">
            <Pagination total={pages} value={page} onChange={setPage} withEdges />
            <Select
              w={110}
              data={PAGE_SIZES}
              value={String(size)}
              onChange={(value) => {
                setSize(Number(value ?? 50))
                setPage(1)
              }}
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
