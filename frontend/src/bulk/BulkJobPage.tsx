import { Alert, Anchor, Badge, Button, Container, Group, Loader, Progress, Stack, Table, Text, Title } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError, type BulkJobReport, fetchJson } from '../api'
import { formatValue, isFinished, REASON_LABELS, STATUS_LABELS } from './bulk'

const numberFormat = new Intl.NumberFormat('pl-PL')
const dateFormat = new Intl.DateTimeFormat('pl-PL', { dateStyle: 'short', timeStyle: 'medium' })

const STATUS_COLORS = { PENDING: 'gray', RUNNING: 'blue', DONE: 'green', INTERRUPTED: 'orange' } as const

/**
 * Status zmiany masowej pod własnym adresem (FR-014): odświeżenie strony i powrót z listy pokazują aktualny stan.
 * Odpytywanie co 2 s do zakończenia (SC-002: postęp co ≤ 5 s); raport z licznikami per powód i przykładami (FR-015).
 */
function BulkJobPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const job = useQuery({
    queryKey: ['bulkJob', id],
    queryFn: ({ signal }) => fetchJson<BulkJobReport>(`/api/bulk-jobs/${id}`, signal),
    refetchInterval: (query) => (isFinished(query.state.data?.status) ? false : 2000),
  })

  if (job.isPending) return <Container py="md"><Loader /></Container>
  if (job.isError) {
    const notFound = job.error instanceof ApiError && job.error.status === 404
    return (
      <Container py="md">
        <Alert color={notFound ? 'yellow' : 'red'} mb="md">
          {notFound ? 'Operacja nie istnieje.' : 'Nie udało się pobrać statusu operacji.'}
        </Alert>
        <Button variant="default" onClick={() => navigate('/')}>Wróć do listy</Button>
      </Container>
    )
  }

  const report = job.data
  const percent = report.total === 0 ? 0 : (report.processed / report.total) * 100
  return (
    <Container size="lg" py="md">
      <Group justify="space-between" mb="md">
        <Group>
          <Title order={2}>Zmiana masowa #{report.id}</Title>
          <Badge color={STATUS_COLORS[report.status]} variant="light">{STATUS_LABELS[report.status]}</Badge>
        </Group>
        {/* Z listy — wstecz (filtry listy zostają); z linku/odświeżenia bez historii w aplikacji — na listę. */}
        <Button variant="default" onClick={() => (window.history.state?.idx > 0 ? navigate(-1) : navigate('/'))}>
          Wróć
        </Button>
      </Group>

      <Stack gap="xs" mb="lg">
        <Text>
          {report.clear
            ? `Wyczyść „${report.attributeName}”`
            : `Ustaw „${report.attributeName}” = ${formatValue(report.value)}`}
          {' — '}
          {report.selection === 'MANUAL' ? 'zaznaczone produkty' : 'wszystkie spełniające filtry'}
          {report.filter && (
            <>
              {' ('}
              <Anchor component={Link} to={`/?${report.filter}`}>filtr listy</Anchor>
              {')'}
            </>
          )}
        </Text>
        <Text size="sm" c="dimmed">
          Uruchomiono {dateFormat.format(new Date(report.createdAt))}
          {report.finishedAt && `, zakończono ${dateFormat.format(new Date(report.finishedAt))}`}
        </Text>
        <Progress value={percent} animated={report.status === 'RUNNING'} size="lg" />
        <Text size="sm">
          Przetworzono {numberFormat.format(report.processed)} / {numberFormat.format(report.total)}
        </Text>
      </Stack>

      {report.status === 'PENDING' && (
        <Alert color="gray" mb="md">Operacja czeka w kolejce — wystartuje po zakończeniu poprzedniej.</Alert>
      )}
      {report.status === 'INTERRUPTED' && (
        <Alert color="orange" mb="md">
          Operacja została przerwana (restart systemu). Wyniki poniżej obejmują produkty przetworzone przed
          przerwaniem; pozostałe nie zostały zmienione.
        </Alert>
      )}

      <Table withTableBorder mb="lg" maw={420}>
        <Table.Tbody>
          <CounterRow label="Wszystkich" value={report.total} />
          <CounterRow label="Zmienionych" value={report.changed} color="green" />
          <CounterRow label="Pominiętych" value={report.skipped} color={report.skipped > 0 ? 'orange' : undefined} />
          <CounterRow label="Nieudanych" value={report.failed} color={report.failed > 0 ? 'red' : undefined} />
        </Table.Tbody>
      </Table>

      {report.reasons.length > 0 && (
        <>
          <Title order={4} mb="xs">Pominięte i nieudane</Title>
          <Table striped>
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Wynik</Table.Th>
                <Table.Th>Powód</Table.Th>
                <Table.Th>Liczba</Table.Th>
                <Table.Th>Przykłady</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {report.reasons.map((r) => (
                <Table.Tr key={`${r.result}/${r.reason}`}>
                  <Table.Td>{r.result === 'SKIPPED' ? 'Pominięty' : 'Nieudany'}</Table.Td>
                  <Table.Td>{REASON_LABELS[r.reason] ?? r.reason}</Table.Td>
                  <Table.Td>{numberFormat.format(r.count)}</Table.Td>
                  <Table.Td>
                    <Stack gap={0}>
                      {r.examples.map((e) => (
                        <Anchor key={e.id} component={Link} to={`/products/${e.id}`} size="sm">
                          {e.name}
                        </Anchor>
                      ))}
                    </Stack>
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </>
      )}
    </Container>
  )
}

function CounterRow({ label, value, color }: { label: string; value: number; color?: string }) {
  return (
    <Table.Tr>
      <Table.Td>{label}</Table.Td>
      <Table.Td ta="right" c={color} fw={500}>{numberFormat.format(value)}</Table.Td>
    </Table.Tr>
  )
}

export default BulkJobPage
