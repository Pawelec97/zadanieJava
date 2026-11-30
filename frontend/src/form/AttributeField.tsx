import {
  ActionIcon,
  Button,
  Group,
  Input,
  MultiSelect,
  type OptionsFilter,
  SegmentedControl,
  Select,
  Stack,
  TextInput,
} from '@mantine/core'
import { useDebouncedValue } from '@mantine/hooks'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { type Control, Controller } from 'react-hook-form'
import { type AttributeFieldDef, type DictionaryValueAdded, fetchJson, sendJson, type ValueOption } from '../api'
import type { FormValues } from './productForm'

interface Props {
  field: AttributeFieldDef
  control: Control<FormValues>
  /** Etykiety wartości słownika (id → tekst) znane formularzowi. */
  labels: Record<string, string>
  onLabels: (labels: Record<string, string>) => void
}

/** Pole atrybutu wg typu (FR-004/005). Wartość w formularzu to zawsze lista tekstów (productForm.ts FormValues). */
function AttributeField({ field, control, labels, onLabels }: Props) {
  const label = field.name
  return (
    <Controller
      control={control}
      name={`attributes.${field.attributeId}`}
      render={({ field: { value, onChange }, fieldState }) => {
        const values = value ?? []
        const error = fieldState.error?.message
        switch (field.type) {
          case 'BOOLEAN':
            return (
              <Input.Wrapper label={label} withAsterisk={field.required} error={error}>
                <div>
                  <SegmentedControl
                    data={[
                      { value: '', label: '—' },
                      { value: 'true', label: 'Tak' },
                      { value: 'false', label: 'Nie' },
                    ]}
                    value={values[0] ?? ''}
                    onChange={(v) => onChange(v ? [v] : [])}
                  />
                </div>
              </Input.Wrapper>
            )
          case 'DICTIONARY':
            return (
              <DictionaryInput
                field={field}
                values={values}
                onChange={onChange}
                error={error}
                labels={labels}
                onLabels={onLabels}
              />
            )
          default:
            return field.multiValue ? (
              <MultiTextInput field={field} values={values} onChange={onChange} error={error} />
            ) : (
              <TextInput
                label={label}
                withAsterisk={field.required}
                inputMode={field.type === 'NUMBER' ? 'decimal' : undefined}
                placeholder={field.type === 'NUMBER' ? 'np. 12,5' : undefined}
                value={values[0] ?? ''}
                onChange={(e) => onChange([e.currentTarget.value])}
                error={error}
              />
            )
        }
      }}
    />
  )
}

function MultiTextInput({ field, values, onChange, error }: {
  field: AttributeFieldDef
  values: string[]
  onChange: (values: string[]) => void
  error?: string
}) {
  const rows = values.length > 0 ? values : ['']
  return (
    <Input.Wrapper label={`${field.name} (kilka wartości)`} withAsterisk={field.required} error={error}>
      <Stack gap={4}>
        {rows.map((v, i) => (
          <Group key={i} gap={4} wrap="nowrap">
            <TextInput
              flex={1}
              inputMode={field.type === 'NUMBER' ? 'decimal' : undefined}
              value={v}
              onChange={(e) => onChange(rows.map((r, j) => (j === i ? e.currentTarget.value : r)))}
            />
            <ActionIcon variant="subtle" color="gray" aria-label="Usuń wartość" onClick={() => onChange(rows.filter((_, j) => j !== i))}>
              ✕
            </ActionIcon>
          </Group>
        ))}
        <Button variant="subtle" size="compact-sm" w="fit-content" onClick={() => onChange([...rows, ''])}>
          + Dodaj wartość
        </Button>
      </Stack>
    </Input.Wrapper>
  )
}

const MIN_QUERY = 2
const serverFiltered: OptionsFilter = ({ options }) => options

/** Pole słownikowe: podpowiedzi z API (słownik bywa duży — nie ładujemy go w całości). */
function DictionaryInput({ field, values, onChange, error, labels, onLabels }: {
  field: AttributeFieldDef
  values: string[]
  onChange: (values: string[]) => void
  error?: string
  labels: Record<string, string>
  onLabels: (labels: Record<string, string>) => void
}) {
  const [search, setSearch] = useState('')
  const [debounced] = useDebouncedValue(search.trim(), 250)
  const options = useQuery({
    queryKey: ['dictionaryValues', field.attributeId, debounced],
    queryFn: ({ signal }) =>
      fetchJson<ValueOption[]>(
        `/api/attributes/${field.attributeId}/values?q=${encodeURIComponent(debounced)}&limit=20`,
        signal,
      ),
    enabled: debounced.length >= MIN_QUERY,
    staleTime: 60_000,
  })

  // Wybrane wartości zawsze na liście opcji (z etykietą), plus podpowiedzi z serwera.
  const selected = values.map((id) => ({ value: id, label: labels[id] ?? `#${id}` }))
  const suggested = (options.data ?? [])
    .filter((o) => !values.includes(String(o.id)))
    .map((o) => ({ value: String(o.id), label: o.value }))

  // US5: „Dodaj …”, gdy wpisanej wartości nie ma wśród podpowiedzi (porównanie jak normalizacja słownika —
  // ostatecznie i tak rozstrzyga serwer: wartość równa istniejącej zwraca istniejącą pozycję).
  const typed = search.trim()
  const exists = [...selected, ...suggested].some((o) => normalize(o.label) === normalize(typed))
  const addOption = typed.length > 0 && !exists ? [{ value: ADD, label: `Dodaj „${typed}”` }] : []
  const data = [...selected, ...suggested, ...addOption]

  const queryClient = useQueryClient()
  const add = useMutation({
    mutationFn: (value: string) =>
      sendJson<DictionaryValueAdded>(`/api/attributes/${field.attributeId}/values`, 'POST', { value }),
    onSuccess: (added) => {
      onLabels({ [String(added.id)]: added.value })
      queryClient.invalidateQueries({ queryKey: ['dictionaryValues', field.attributeId] })
    },
  })
  const withAdded = async (ids: string[]) => {
    if (!ids.includes(ADD)) return ids
    const added = await add.mutateAsync(typed)
    return [...new Set([...ids.filter((id) => id !== ADD), String(added.id)])]
  }
  const remember = (ids: string[]) => {
    const known = Object.fromEntries((options.data ?? []).filter((o) => ids.includes(String(o.id))).map((o) => [String(o.id), o.value]))
    if (Object.keys(known).length > 0) onLabels(known)
  }
  const common = {
    label: field.name,
    withAsterisk: field.required,
    error,
    data,
    searchable: true,
    clearable: true,
    filter: serverFiltered, // filtruje serwer
    nothingFoundMessage: debounced.length < MIN_QUERY ? `Wpisz min. ${MIN_QUERY} znaki` : 'Brak wartości',
    disabled: add.isPending,
  } as const

  return field.multiValue ? (
    <MultiSelect
      {...common}
      value={values}
      searchValue={search}
      onSearchChange={setSearch}
      onChange={async (ids) => {
        remember(ids)
        onChange(await withAdded(ids))
        if (ids.includes(ADD)) setSearch('')
      }}
    />
  ) : (
    <Select
      {...common}
      allowDeselect={false}
      value={values[0] ?? null}
      searchValue={search}
      onSearchChange={setSearch}
      onChange={async (id) => {
        if (id) remember([id])
        const ids = await withAdded(id ? [id] : [])
        onChange(ids)
        if (id === ADD) setSearch(labels[ids[0]] ?? typed)
      }}
    />
  )
}

const ADD = '__add__'

/** Przybliżenie normalizacji słownika z backendu (NFC, zwinięte spacje, trim, lower) — tylko do podpowiedzi. */
function normalize(text: string): string {
  return text.normalize('NFC').replace(/[\s\p{Z}]+/gu, ' ').trim().toLowerCase()
}

export default AttributeField
