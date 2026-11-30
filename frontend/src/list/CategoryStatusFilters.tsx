import { Select, SegmentedControl, Stack, Text } from '@mantine/core'
import type { CategoryOption } from '../api'
import type { StatusFilter } from './listParams'

interface Props {
  categories: CategoryOption[] | undefined
  categoryId: number | undefined
  status: StatusFilter | undefined
  onCategory: (categoryId: number | undefined) => void
  onStatus: (status: StatusFilter | undefined) => void
}

const STATUS_OPTIONS = [
  { value: 'ALL', label: 'Wszystkie' },
  { value: 'DRAFT', label: 'DRAFT' },
  { value: 'ACTIVE', label: 'ACTIVE' },
]

/**
 * Filtr kategorii jako wyszukiwalna lista pełnych ścieżek (research R11) — wpisanie fragmentu
 * ścieżki od razu zawęża ~500 pozycji. Wybór kategorii obejmuje jej podkategorie (FR-006).
 */
function CategoryStatusFilters({ categories, categoryId, status, onCategory, onStatus }: Props) {
  return (
    <>
      <Select
        label="Kategoria (z podkategoriami)"
        placeholder={categories ? 'Wszystkie kategorie' : 'Ładowanie kategorii…'}
        data={(categories ?? []).map((c) => ({ value: String(c.id), label: c.fullNamePath }))}
        value={categoryId !== undefined ? String(categoryId) : null}
        onChange={(value) => onCategory(value ? Number(value) : undefined)}
        searchable
        clearable
        nothingFoundMessage="Brak kategorii"
        limit={100}
        w={420}
        disabled={!categories}
      />
      <Stack gap={4}>
        <Text size="sm" fw={500}>
          Status
        </Text>
        <SegmentedControl
          data={STATUS_OPTIONS}
          value={status ?? 'ALL'}
          onChange={(value) => onStatus(value === 'ALL' ? undefined : (value as StatusFilter))}
        />
      </Stack>
    </>
  )
}

export default CategoryStatusFilters
