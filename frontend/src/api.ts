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
