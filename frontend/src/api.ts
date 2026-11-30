// Klient API i typy zgodne z specs/002-product-list/contracts/api.md.

export type ProductStatus = 'DRAFT' | 'ACTIVE'

export interface ProductListItem {
  id: number
  name: string
  ean: string
  categoryPath: string
  status: ProductStatus
  requiredFilled: number
  requiredTotal: number
  modifiedAt: string
}

export interface ProductListResult {
  items: ProductListItem[]
  page: number
  size: number
  total: number
}

export interface CategoryOption {
  id: number
  fullNamePath: string
  leaf: boolean
}

export interface AttributeOption {
  id: number
  code: string
  name: string
  dictionaryId: number
}

export interface ValueOption {
  id: number
  value: string
}

// --- Formularz produktu (specs/003-product-form/contracts/api.md) ---

export type AttributeType = 'TEXT' | 'NUMBER' | 'BOOLEAN' | 'DICTIONARY'

/** Pole formularza = atrybut obowiązujący w kategorii (z odziedziczonymi). */
export interface AttributeFieldDef {
  attributeId: number
  code: string
  name: string
  type: AttributeType
  multiValue: boolean
  required: boolean
  dictionaryId: number | null
  /** Kategoria na ścieżce, z której atrybut jest dziedziczony (lub wybrana kategoria). */
  originCategoryId: number
  originCategoryName: string
}

/** Jedna wartość w JSON: ustawione jedno pole; `label` tylko w odczycie (etykieta wartości słownika). */
export interface ValueJson {
  text?: string
  number?: string
  bool?: boolean
  dictValueId?: number
  label?: string
}

export interface ProductDetails {
  id: number
  ean: string
  name: string
  status: ProductStatus
  version: number
  categoryId: number
  categoryPath: string
  requiredFilled: number
  requiredTotal: number
  modifiedAt: string
  attributes: { attributeId: number; values: ValueJson[] }[]
}

export interface ProductSaveRequest {
  version?: number
  ean: string
  name: string
  categoryId: number
  status: ProductStatus
  attributes: Record<string, ValueJson[]>
}

export interface DictionaryValueAdded {
  id: number
  value: string
  created: boolean
}

export async function sendJson<T>(url: string, method: 'POST' | 'PUT', body: unknown): Promise<T> {
  const response = await fetch(url, {
    method,
    headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) {
    let errors: Record<string, string> = {}
    if (response.headers.get('content-type')?.includes('json')) {
      const problem = await response.json().catch(() => ({}))
      errors = problem.errors ?? {}
    }
    throw new ApiError(response.status, errors)
  }
  return response.json() as Promise<T>
}

/** Błąd API; dla 400 niesie mapę `errors` z ProblemDetail (parametr/pole → kod). */
export class ApiError extends Error {
  readonly status: number
  readonly errors: Record<string, string>

  constructor(status: number, errors: Record<string, string> = {}) {
    super(`API error ${status}`)
    this.status = status
    this.errors = errors
  }
}

/**
 * Backend jeszcze nie odpowiada (generator ładuje dane — contracts/readiness.md z 001):
 * nginx zwraca 502/503/504, a bez nginx (Vite) — błąd sieci.
 */
export function isBackendStarting(error: unknown): boolean {
  return error instanceof TypeError || (error instanceof ApiError && [502, 503, 504].includes(error.status))
}

export async function fetchJson<T>(url: string, signal?: AbortSignal): Promise<T> {
  const response = await fetch(url, { signal, headers: { Accept: 'application/json' } })
  if (!response.ok) {
    let errors: Record<string, string> = {}
    if (response.headers.get('content-type')?.includes('json')) {
      const body = await response.json().catch(() => ({}))
      errors = body.errors ?? {}
    }
    throw new ApiError(response.status, errors)
  }
  return response.json() as Promise<T>
}

// --- Zmiana masowa (specs/004-bulk-update/contracts/api.md) ---

/** Atrybut do wyboru w zmianie masowej (`GET /api/attributes` bez `type`). */
export interface AttributeDefinition {
  id: number
  code: string
  name: string
  type: AttributeType
  multiValue: boolean
  dictionaryId: number | null
}

/** Dokładnie jedno: ręcznie zaznaczone id albo kryteria listy jako query string. */
export type BulkSelection = { productIds: number[] } | { filter: string }

export interface BulkJobRequest {
  attributeId: number
  value?: ValueJson
  clear?: boolean
  selection: BulkSelection
}

export type BulkJobStatus = 'PENDING' | 'RUNNING' | 'DONE' | 'INTERRUPTED'

export interface BulkJobAccepted {
  id: number
  status: BulkJobStatus
  total: number
}

export interface BulkJobReason {
  result: 'SKIPPED' | 'FAILED'
  reason: string
  count: number
  examples: { id: number; name: string }[]
}

export interface BulkJobReport {
  id: number
  status: BulkJobStatus
  attributeId: number
  attributeName: string
  value: ValueJson | null
  clear: boolean
  selection: 'MANUAL' | 'FILTER'
  filter: string | null
  total: number
  processed: number
  changed: number
  skipped: number
  failed: number
  createdAt: string
  startedAt: string | null
  finishedAt: string | null
  reasons: BulkJobReason[]
}

export interface BulkJobSummary {
  id: number
  status: BulkJobStatus
  attributeName: string
  total: number
  processed: number
  createdAt: string
}
