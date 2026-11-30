import { Select } from '@mantine/core'
import { useDebouncedValue } from '@mantine/hooks'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { type AttributeOption, fetchJson, type ValueOption } from '../api'

interface Props {
  attributes: AttributeOption[] | undefined
  attributeId: number | undefined
  valueId: number | undefined
  /** Etykieta wartości z linku (pobrana przez stronę listy przy sprawdzaniu parametrów). */
  valueLabel: string | undefined
  onChange: (filter: { attributeId: number; valueId: number } | undefined) => void
}

const MIN_QUERY = 2
const DEBOUNCE_MS = 250

/**
 * Filtr „wszystkie produkty z wartością X atrybutu Y” (US4). Wartości podpowiadane z API
 * (słownik bywa duży — 25 000 pozycji), nie ładowane w całości. Do adresu trafia dopiero para
 * (atrybut, wartość); sam wybrany atrybut to stan lokalny.
 */
function DictionaryFilter({ attributes, attributeId, valueId, valueLabel, onChange }: Props) {
  const [pickedAttribute, setPickedAttribute] = useState<number | undefined>(attributeId)
  const [search, setSearch] = useState('')
  const [debouncedSearch] = useDebouncedValue(search.trim(), DEBOUNCE_MS)

  // Filtr ustawiony z zewnątrz (wstecz/dalej, link) → pokaż jego atrybut. Usunięcie filtra (np. „×”
  // przy wartości) nie kasuje wybranego atrybutu — można od razu wybrać inną wartość.
  const [lastAttributeId, setLastAttributeId] = useState(attributeId)
  if (attributeId !== lastAttributeId) {
    setLastAttributeId(attributeId)
    if (attributeId !== undefined) setPickedAttribute(attributeId)
  }

  const options = useQuery({
    queryKey: ['dictionaryValues', pickedAttribute, debouncedSearch],
    queryFn: ({ signal }) =>
      fetchJson<ValueOption[]>(
        `/api/attributes/${pickedAttribute}/values?q=${encodeURIComponent(debouncedSearch)}&limit=20`,
        signal,
      ),
    enabled: pickedAttribute !== undefined && debouncedSearch.length >= MIN_QUERY,
    staleTime: 60_000,
  })

  const selected = attributeId === pickedAttribute && valueId !== undefined
  const valueData = [
    ...(selected && valueLabel ? [{ value: String(valueId), label: valueLabel }] : []),
    ...(options.data ?? [])
      .filter((o) => !(selected && o.id === valueId))
      .map((o) => ({ value: String(o.id), label: o.value })),
  ]

  return (
    <>
      <Select
        label="Atrybut słownikowy"
        placeholder={attributes ? 'Wybierz atrybut' : 'Ładowanie…'}
        data={(attributes ?? []).map((a) => ({ value: String(a.id), label: a.name }))}
        value={pickedAttribute !== undefined ? String(pickedAttribute) : null}
        onChange={(value) => {
          setPickedAttribute(value ? Number(value) : undefined)
          setSearch('')
          if (attributeId !== undefined) onChange(undefined) // zmiana atrybutu kasuje poprzedni filtr
        }}
        searchable
        clearable
        disabled={!attributes}
        w={220}
      />
      <Select
        label="Wartość"
        placeholder={pickedAttribute === undefined ? 'Najpierw atrybut' : `Wpisz min. ${MIN_QUERY} znaki`}
        data={valueData}
        value={selected ? String(valueId) : null}
        onChange={(value) => {
          if (value && pickedAttribute !== undefined) onChange({ attributeId: pickedAttribute, valueId: Number(value) })
          else onChange(undefined)
        }}
        searchable
        clearable
        allowDeselect={false} // ponowny wybór tej samej wartości nie usuwa filtra; usuwa „×”
        searchValue={search}
        onSearchChange={setSearch}
        filter={({ options: all }) => all} // filtruje serwer (dopasowanie po normalizacji, prefiks pierwszy)
        nothingFoundMessage={
          debouncedSearch.length < MIN_QUERY ? `Wpisz min. ${MIN_QUERY} znaki` : options.isFetching ? 'Szukam…' : 'Brak wartości'
        }
        disabled={pickedAttribute === undefined}
        w={260}
      />
    </>
  )
}

export default DictionaryFilter
