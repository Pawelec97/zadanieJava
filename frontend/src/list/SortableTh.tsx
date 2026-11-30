import { Table, UnstyledButton } from '@mantine/core'
import { defaultDir, type SortDir, type SortField } from './listParams'

interface Props {
  field: SortField
  label: string
  sort: SortField
  dir: SortDir
  onSort: (sort: SortField, dir: SortDir) => void
}

/**
 * Nagłówek kolumny z sortowaniem (FR-011): klik w aktywną kolumnę odwraca kierunek,
 * w inną — sortuje po niej w jej domyślnym kierunku (data: od najnowszych, nazwa: A→Z).
 */
function SortableTh({ field, label, sort, dir, onSort }: Props) {
  const active = sort === field
  const arrow = active ? (dir === 'asc' ? ' ▲' : ' ▼') : ''
  const next: SortDir = active ? (dir === 'asc' ? 'desc' : 'asc') : defaultDir(field)

  return (
    <Table.Th aria-sort={active ? (dir === 'asc' ? 'ascending' : 'descending') : 'none'}>
      <UnstyledButton fw={700} fz="sm" onClick={() => onSort(field, next)}>
        {label}
        {arrow}
      </UnstyledButton>
    </Table.Th>
  )
}

export default SortableTh
