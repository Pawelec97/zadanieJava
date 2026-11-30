// Stan listy ↔ parametry adresu (spec 002, FR-013/014/016, contracts/api.md).
// Te same nazwy co w GET /api/products — link do widoku jest jednocześnie zapytaniem do API.

export type SortField = 'modifiedAt' | 'name'
export type SortDir = 'asc' | 'desc'
export type StatusFilter = 'DRAFT' | 'ACTIVE'

export interface ListState {
  q?: string
  categoryId?: number
  status?: StatusFilter
  attributeId?: number
  valueId?: number
  sort: SortField
  dir: SortDir
  page: number
  size: number
}

export const PAGE_SIZES = [25, 50, 100] as const
export const DEFAULT_SIZE = 50
export const MIN_NAME_QUERY = 3

const DEFAULT_DIR: Record<SortField, SortDir> = { modifiedAt: 'desc', name: 'asc' }

export function defaultDir(sort: SortField): SortDir {
  return DEFAULT_DIR[sort]
}

/** Co z frazy zrobi backend: 13 cyfr → EAN, 7–12 → prefiks EAN, inaczej fragment nazwy (FR-004/005). */
export function queryProblem(q: string): string | undefined {
  if (/^\d+$/.test(q)) {
    if (q.length > 13) return 'EAN ma 13 cyfr.'
    if (q.length >= 7) return undefined
  }
  return [...q].length < MIN_NAME_QUERY ? `Wpisz co najmniej ${MIN_NAME_QUERY} znaki.` : undefined
}

export interface ParsedList {
  state: ListState
  /** Pominięte parametry — do krótkiej informacji dla użytkownika (FR-014). */
  warnings: string[]
}

export function parseListParams(params: URLSearchParams): ParsedList {
  const warnings: string[] = []

  const rawSort = params.get('sort')
  let sort: SortField = 'modifiedAt'
  if (rawSort === 'modifiedAt' || rawSort === 'name') sort = rawSort
  else if (rawSort !== null) warnings.push('Nieznane sortowanie — użyto domyślnego.')

  const rawDir = params.get('dir')
  let dir = defaultDir(sort)
  if (rawDir === 'asc' || rawDir === 'desc') dir = rawDir
  else if (rawDir !== null) warnings.push('Nieznany kierunek sortowania — użyto domyślnego.')

  const page = positiveInt(params.get('page')) ?? 1
  if (params.has('page') && positiveInt(params.get('page')) === undefined) {
    warnings.push('Nieprawidłowy numer strony — pokazano pierwszą stronę.')
  }

  const rawSize = positiveInt(params.get('size'))
  const size = rawSize !== undefined && (PAGE_SIZES as readonly number[]).includes(rawSize) ? rawSize : DEFAULT_SIZE
  if (params.has('size') && size !== rawSize) warnings.push('Nieobsługiwany rozmiar strony — użyto 50.')

  let q: string | undefined = params.get('q')?.trim() || undefined
  if (q !== undefined) {
    const problem = queryProblem(q)
    if (problem) {
      warnings.push(`Pominięto wyszukiwanie: ${problem}`)
      q = undefined
    }
  }

  const categoryId = optionalId(params, 'categoryId', 'kategorię', warnings)

  const rawStatus = params.get('status')
  let status: StatusFilter | undefined
  if (rawStatus === 'DRAFT' || rawStatus === 'ACTIVE') status = rawStatus
  else if (rawStatus !== null) warnings.push('Nieznany status — pominięto filtr statusu.')

  let attributeId = optionalId(params, 'attributeId', 'atrybut', warnings)
  let valueId = optionalId(params, 'valueId', 'wartość słownika', warnings)
  if ((attributeId === undefined) !== (valueId === undefined)) {
    if (params.has('attributeId') && params.has('valueId')) {
      // jeden z pary był niepoprawny — ostrzeżenie już dodane
    } else {
      warnings.push('Filtr słownikowy wymaga atrybutu i wartości — pominięto go.')
    }
    attributeId = undefined
    valueId = undefined
  }

  return { state: { q, categoryId, status, attributeId, valueId, sort, dir, page, size }, warnings }
}

/** Tylko wartości różne od domyślnych — krótkie linki; kolejność parametrów stała. */
export function toSearchParams(state: ListState): URLSearchParams {
  const out = new URLSearchParams()
  if (state.q) out.set('q', state.q)
  if (state.categoryId !== undefined) out.set('categoryId', String(state.categoryId))
  if (state.status) out.set('status', state.status)
  if (state.attributeId !== undefined && state.valueId !== undefined) {
    out.set('attributeId', String(state.attributeId))
    out.set('valueId', String(state.valueId))
  }
  if (state.sort !== 'modifiedAt') out.set('sort', state.sort)
  if (state.dir !== defaultDir(state.sort)) out.set('dir', state.dir)
  if (state.page !== 1) out.set('page', String(state.page))
  if (state.size !== DEFAULT_SIZE) out.set('size', String(state.size))
  return out
}

/**
 * Same filtry (bez sortowania i stronicowania) — zbiór produktów, którego dotyczy zaznaczenie i zmiana masowa
 * (004): ich zmiana czyści ręczne zaznaczenie (FR-002), a „wszystkie spełniające filtry” wysyła ten tekst.
 */
export function filterParams(state: ListState): string {
  return toSearchParams({ ...state, sort: 'modifiedAt', dir: defaultDir('modifiedAt'), page: 1, size: DEFAULT_SIZE })
    .toString()
}

/** Zmiana filtra, sortowania lub rozmiaru strony wraca na stronę 1 (FR-016); sama zmiana strony — nie. */
export function updateList(state: ListState, patch: Partial<ListState>): ListState {
  const onlyPage = Object.keys(patch).every((key) => key === 'page')
  return { ...state, ...patch, page: onlyPage ? (patch.page ?? state.page) : 1 }
}

function positiveInt(raw: string | null): number | undefined {
  if (raw === null || !/^\d+$/.test(raw)) return undefined
  const value = Number(raw)
  return Number.isSafeInteger(value) && value >= 1 ? value : undefined
}

function optionalId(params: URLSearchParams, name: string, label: string, warnings: string[]): number | undefined {
  if (!params.has(name)) return undefined
  const value = positiveInt(params.get(name))
  if (value === undefined) warnings.push(`Nieprawidłowy parametr — pominięto ${label}.`)
  return value
}
