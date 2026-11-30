// Reguły formularza produktu (spec 003). Front tylko dubluje reguły systemu (konstytucja II) —
// rozstrzyga zawsze backend; tu: kompletność na żywo, format liczb i EAN, budowa żądania, podgląd zmiany kategorii.

import type { AttributeFieldDef, ProductDetails, ProductSaveRequest, ProductStatus, ValueJson } from '../api'

/**
 * Stan formularza: jedna postać dla wszystkich typów — lista tekstów na atrybut (tekst; liczba jako wpisany tekst;
 * "true"/"false"; id wartości słownika). Klucz = id atrybutu jako tekst.
 */
export interface FormValues {
  ean: string
  name: string
  categoryId: string | null
  status: ProductStatus
  attributes: Record<string, string[]>
}

export const NAME_MAX = 255
export const TEXT_MAX = 1000
export const NUMBER_SCALE_MAX = 4
export const NUMBER_INTEGER_DIGITS_MAX = 15

/** Biały znak także U+00A0 i inne spacje Unicode — jak AttributeValueRules w backendzie. */
const ONLY_WHITESPACE = /^[\s\p{Z}]*$/u

/** FR-006: uzupełniony, gdy jest co najmniej jedna wartość niepusta (false, 0 — tak; "", same spacje — nie). */
export function isFilled(values: string[] | undefined): boolean {
  return (values ?? []).some((v) => v !== undefined && v !== null && !ONLY_WHITESPACE.test(v))
}

export function completeness(fields: AttributeFieldDef[], attributes: Record<string, string[]>) {
  const required = fields.filter((f) => f.required)
  const filled = required.filter((f) => isFilled(attributes[String(f.attributeId)])).length
  return { filled, total: required.length }
}

/** Pola w grupach wg kategorii pochodzenia, w kolejności z backendu (od korzenia do wybranej kategorii). */
export function groupByOrigin(fields: AttributeFieldDef[]) {
  const groups = new Map<number, { categoryId: number; categoryName: string; fields: AttributeFieldDef[] }>()
  for (const f of fields) {
    const group = groups.get(f.originCategoryId)
    if (group) {
      group.fields.push(f)
    } else {
      groups.set(f.originCategoryId, { categoryId: f.originCategoryId, categoryName: f.originCategoryName, fields: [f] })
    }
  }
  return [...groups.values()]
}

export function missingRequired(fields: AttributeFieldDef[], attributes: Record<string, string[]>) {
  return fields.filter((f) => f.required && !isFilled(attributes[String(f.attributeId)]))
}

export type DecimalResult = { ok: true; value: string } | { ok: false; error: string }

/** Liczba z przecinkiem lub kropką → tekst dziesiętny z kropką; te same limity co ProductValidator. */
export function parseDecimal(input: string): DecimalResult {
  const normalized = input.trim().replace(',', '.')
  if (!/^-?\d+(\.\d+)?$/.test(normalized)) {
    return { ok: false, error: 'Wpisz liczbę, np. 12,5' }
  }
  const [integerPart, fraction = ''] = normalized.replace('-', '').split('.')
  if (fraction.replace(/0+$/, '').length > NUMBER_SCALE_MAX) {
    return { ok: false, error: `Maksymalnie ${NUMBER_SCALE_MAX} miejsca po przecinku` }
  }
  if (integerPart.replace(/^0+(?=\d)/, '').length > NUMBER_INTEGER_DIGITS_MAX) {
    return { ok: false, error: 'Liczba jest za duża' }
  }
  return { ok: true, value: normalized }
}

/** EAN-13: 13 cyfr, cyfra kontrolna z wag 1,3,1,3… od lewej — jak Ean13 w backendzie. */
export function isValidEan13(ean: string): boolean {
  if (!/^\d{13}$/.test(ean)) return false
  const sum = [...ean.slice(0, 12)].reduce((acc, d, i) => acc + Number(d) * (i % 2 === 0 ? 1 : 3), 0)
  return (10 - (sum % 10)) % 10 === Number(ean[12])
}

function toValueJson(field: AttributeFieldDef, raw: string): ValueJson {
  switch (field.type) {
    case 'TEXT':
      return { text: raw }
    case 'NUMBER': {
      const parsed = parseDecimal(raw)
      return { number: parsed.ok ? parsed.value : raw }
    }
    case 'BOOLEAN':
      return { bool: raw === 'true' }
    case 'DICTIONARY':
      return { dictValueId: Number(raw) }
  }
}

/**
 * Żądanie zapisu (data-model.md 003): tylko atrybuty bieżącej kategorii — wartości spoza niej zostają w stanie
 * formularza, ale nie trafiają do żądania (decyzja 4: usuwane przy zapisie); puste wartości pomijane.
 */
export function buildPayload(values: FormValues, fields: AttributeFieldDef[], version?: number): ProductSaveRequest {
  const attributes: Record<string, ValueJson[]> = {}
  for (const field of fields) {
    const raw = (values.attributes[String(field.attributeId)] ?? []).filter((v) => isFilled([v]))
    if (raw.length > 0) attributes[String(field.attributeId)] = raw.map((v) => toValueJson(field, v))
  }
  return {
    ...(version !== undefined ? { version } : {}),
    ean: values.ean.trim(),
    name: values.name.trim(),
    categoryId: Number(values.categoryId),
    status: values.status,
    attributes,
  }
}

/** Podgląd zmiany kategorii (FR-011): wypełnione atrybuty spoza nowej kategorii — zostaną usunięte przy zapisie. */
export function removedOnCategoryChange(
  attributes: Record<string, string[]>,
  newFields: AttributeFieldDef[],
): string[] {
  const kept = new Set(newFields.map((f) => String(f.attributeId)))
  return Object.entries(attributes)
    .filter(([id, values]) => !kept.has(id) && isFilled(values))
    .map(([id]) => id)
}

/** Odczyt produktu → stan formularza (+ etykiety wartości słownika do pól). */
export function toFormValues(product: ProductDetails): { values: FormValues; labels: Record<string, string> } {
  const attributes: Record<string, string[]> = {}
  const labels: Record<string, string> = {}
  for (const { attributeId, values } of product.attributes) {
    attributes[String(attributeId)] = values.map((v) => {
      if (v.text !== undefined) return v.text
      if (v.number !== undefined) return v.number.replace('.', ',')
      if (v.bool !== undefined) return String(v.bool)
      if (v.label !== undefined) labels[String(v.dictValueId)] = v.label
      return String(v.dictValueId)
    })
  }
  return {
    values: {
      ean: product.ean,
      name: product.name,
      categoryId: String(product.categoryId),
      status: product.status,
      attributes,
    },
    labels,
  }
}

/**
 * Czy treść formularza różni się od wczytanej wersji — porównanie znaczenia, nie struktury: puste pola i klucze
 * po polach innej kategorii nie są zmianą (powrót do poprzedniej kategorii = brak zmian).
 */
export function hasChanges(current: FormValues, loaded: FormValues): boolean {
  const essence = (v: FormValues) =>
    JSON.stringify({
      ean: v.ean,
      name: v.name,
      categoryId: v.categoryId,
      status: v.status,
      attributes: Object.entries(v.attributes ?? {})
        .map(([id, values]) => [id, (values ?? []).filter((x) => isFilled([x]))] as const)
        .filter(([, values]) => values.length > 0)
        .sort(([a], [b]) => a.localeCompare(b)),
    })
  return essence(current) !== essence(loaded)
}

export const EMPTY_FORM: FormValues ={ ean: '', name: '', categoryId: null, status: 'DRAFT', attributes: {} }
