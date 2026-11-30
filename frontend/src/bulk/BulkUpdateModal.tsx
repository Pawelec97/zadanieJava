import { Alert, Button, Group, Modal, type OptionsFilter, SegmentedControl, Select, Stack, Text, TextInput } from '@mantine/core'
import { useDebouncedValue } from '@mantine/hooks'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import {
  ApiError,
  type AttributeDefinition,
  type BulkJobAccepted,
  type BulkJobRequest,
  type BulkSelection,
  fetchJson,
  sendJson,
  type ValueJson,
  type ValueOption,
} from '../api'
import { DEFINITION_ERRORS, formatValue } from './bulk'
import { parseDecimal } from '../form/productForm'

interface Props {
  opened: boolean
  onClose: () => void
  selection: BulkSelection
  count: number
}

const numberFormat = new Intl.NumberFormat('pl-PL')

/**
 * Definicja zmiany masowej (FR-003/004/005): atrybut, wartość wg typu albo „wyczyść”, podsumowanie i start.
 * Front sprawdza tylko format liczby; resztę (typ, słownik, pusty zbiór) rozstrzyga backend błędami przy polach.
 */
function BulkUpdateModal({ opened, onClose, selection, count }: Props) {
  const navigate = useNavigate()
  const [attributeId, setAttributeId] = useState<string | null>(null)
  const [mode, setMode] = useState<'set' | 'clear'>('set')
  const [input, setInput] = useState('')
  const [bool, setBool] = useState<'true' | 'false'>('true')
  const [dictValue, setDictValue] = useState<ValueOption | null>(null)

  const attributes = useQuery({
    queryKey: ['attributes', 'all'],
    queryFn: ({ signal }) => fetchJson<AttributeDefinition[]>('/api/attributes', signal),
    staleTime: Infinity,
    enabled: opened,
  })
  const attribute = attributes.data?.find((a) => String(a.id) === attributeId)

  const pickAttribute = (id: string | null) => {
    setAttributeId(id)
    setInput('')
    setDictValue(null)
    start.reset()
  }

  // Wartość do wysłania; błąd formatu liczby pokazujemy od razu, bez pytania serwera.
  let value: ValueJson | undefined
  let localError: string | undefined
  if (attribute && mode === 'set') {
    switch (attribute.type) {
      case 'TEXT':
        value = input.trim() ? { text: input } : undefined
        break
      case 'NUMBER':
        if (input.trim()) {
          const parsed = parseDecimal(input)
          if (parsed.ok) value = { number: parsed.value }
          else localError = parsed.error
        }
        break
      case 'BOOLEAN':
        value = { bool: bool === 'true' }
        break
      case 'DICTIONARY':
        value = dictValue ? { dictValueId: dictValue.id, label: dictValue.value } : undefined
        break
    }
  }

  const start = useMutation({
    mutationFn: (request: BulkJobRequest) => sendJson<BulkJobAccepted>('/api/bulk-jobs', 'POST', request),
    onSuccess: (accepted) => navigate(`/bulk-jobs/${accepted.id}`),
  })
  const serverErrors = start.error instanceof ApiError ? start.error.errors : {}
  const describe = (code: string | undefined) => (code ? (DEFINITION_ERRORS[code] ?? code) : undefined)
  const otherErrors = Object.entries(serverErrors).filter(([field]) => !['attributeId', 'value'].includes(field))

  const canStart = attribute !== undefined && count > 0 && (mode === 'clear' || value !== undefined) && !localError
  const submit = () => {
    if (!attribute) return
    const { label: _label, ...plain } = value ?? {}
    start.mutate({
      attributeId: attribute.id,
      ...(mode === 'clear' ? { clear: true } : { value: plain }),
      selection,
    })
  }

  return (
    <Modal opened={opened} onClose={onClose} title="Zmiana masowa" size="lg">
      <Stack>
        <Select
          label="Atrybut"
          placeholder="Wybierz atrybut"
          searchable
          data={(attributes.data ?? []).map((a) => ({ value: String(a.id), label: a.name }))}
          value={attributeId}
          onChange={pickAttribute}
          nothingFoundMessage="Brak atrybutów"
          error={describe(serverErrors.attributeId)}
        />

        {attribute && (
          <SegmentedControl
            data={[
              { value: 'set', label: 'Ustaw wartość' },
              { value: 'clear', label: 'Wyczyść wartość' },
            ]}
            value={mode}
            onChange={(v) => setMode(v as 'set' | 'clear')}
          />
        )}

        {attribute && mode === 'set' && (
          <ValueInput
            attribute={attribute}
            input={input}
            onInput={setInput}
            bool={bool}
            onBool={setBool}
            dictValue={dictValue}
            onDictValue={setDictValue}
            error={localError ?? describe(serverErrors.value)}
          />
        )}
        {attribute?.multiValue && mode === 'set' && (
          <Text size="sm" c="dimmed">
            Atrybut wielowartościowy — ustawiana wartość zastąpi wszystkie dotychczasowe.
          </Text>
        )}

        {attribute && (
          <Alert color="blue">
            {mode === 'clear'
              ? `Wyczyścisz „${attribute.name}” dla ${numberFormat.format(count)} produktów.`
              : `Ustawisz „${attribute.name}” = ${value ? formatValue(value) : '…'} dla ${numberFormat.format(count)} produktów.`}
            <Text size="sm" c="dimmed" mt={4}>
              Produkty, w których zmiana jest niedozwolona (atrybut spoza kategorii, wymagany w aktywnym), zostaną
              pominięte z powodem w raporcie.
            </Text>
          </Alert>
        )}

        {otherErrors.length > 0 && (
          <Alert color="red">
            {otherErrors.map(([field, code]) => (
              <div key={field}>{describe(code)}</div>
            ))}
          </Alert>
        )}
        {start.isError && !(start.error instanceof ApiError && start.error.status === 400) && (
          <Alert color="red">Nie udało się uruchomić operacji.</Alert>
        )}

        <Group justify="flex-end">
          <Button variant="default" onClick={onClose}>
            Anuluj
          </Button>
          <Button onClick={submit} disabled={!canStart} loading={start.isPending}>
            Uruchom
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}

function ValueInput({ attribute, input, onInput, bool, onBool, dictValue, onDictValue, error }: {
  attribute: AttributeDefinition
  input: string
  onInput: (v: string) => void
  bool: 'true' | 'false'
  onBool: (v: 'true' | 'false') => void
  dictValue: ValueOption | null
  onDictValue: (v: ValueOption | null) => void
  error?: string
}) {
  switch (attribute.type) {
    case 'BOOLEAN':
      return (
        <SegmentedControl
          data={[
            { value: 'true', label: 'Tak' },
            { value: 'false', label: 'Nie' },
          ]}
          value={bool}
          onChange={(v) => onBool(v as 'true' | 'false')}
        />
      )
    case 'DICTIONARY':
      return <DictionaryValueSelect attributeId={attribute.id} value={dictValue} onChange={onDictValue} error={error} />
    default:
      return (
        <TextInput
          label="Wartość"
          inputMode={attribute.type === 'NUMBER' ? 'decimal' : undefined}
          placeholder={attribute.type === 'NUMBER' ? 'np. 12,5' : undefined}
          value={input}
          onChange={(e) => onInput(e.currentTarget.value)}
          error={error}
        />
      )
  }
}

const MIN_QUERY = 2
const serverFiltered: OptionsFilter = ({ options }) => options

/** Wartość z podpowiedzi słownika atrybutu (bez dodawania nowych — to robi formularz, 003). */
function DictionaryValueSelect({ attributeId, value, onChange, error }: {
  attributeId: number
  value: ValueOption | null
  onChange: (v: ValueOption | null) => void
  error?: string
}) {
  const [search, setSearch] = useState('')
  const [debounced] = useDebouncedValue(search.trim(), 250)
  const options = useQuery({
    queryKey: ['dictionaryValues', attributeId, debounced],
    queryFn: ({ signal }) =>
      fetchJson<ValueOption[]>(`/api/attributes/${attributeId}/values?q=${encodeURIComponent(debounced)}&limit=20`, signal),
    enabled: debounced.length >= MIN_QUERY,
    staleTime: 60_000,
  })
  const known = [...(value ? [value] : []), ...(options.data ?? []).filter((o) => o.id !== value?.id)]
  return (
    <Select
      label="Wartość"
      placeholder="Wpisz, aby wyszukać"
      searchable
      clearable
      filter={serverFiltered}
      data={known.map((o) => ({ value: String(o.id), label: o.value }))}
      value={value ? String(value.id) : null}
      searchValue={search}
      onSearchChange={setSearch}
      onChange={(id) => onChange(known.find((o) => String(o.id) === id) ?? null)}
      nothingFoundMessage={debounced.length < MIN_QUERY ? `Wpisz min. ${MIN_QUERY} znaki` : 'Brak wartości'}
      error={error}
    />
  )
}

export default BulkUpdateModal
