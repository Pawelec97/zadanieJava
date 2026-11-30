// Teksty zmiany masowej (004): powody z raportu, statusy i błędy definicji — kody z contracts/api.md.
import type { BulkJobStatus, ValueJson } from '../api'

export const REASON_LABELS: Record<string, string> = {
  ATTRIBUTE_NOT_IN_CATEGORY: 'Atrybut nie należy do kategorii produktu',
  REQUIRED_FOR_ACTIVE: 'Wymagany dla produktu aktywnego',
  CONCURRENT_MODIFICATION: 'Zmieniony równolegle',
  UNEXPECTED: 'Nieoczekiwany błąd',
}

export const STATUS_LABELS: Record<BulkJobStatus, string> = {
  PENDING: 'Oczekuje',
  RUNNING: 'W toku',
  DONE: 'Zakończona',
  INTERRUPTED: 'Przerwana',
}

export const DEFINITION_ERRORS: Record<string, string> = {
  REQUIRED: 'Podaj wartość albo wybierz „Wyczyść wartość”.',
  NOT_FOUND: 'Atrybut nie istnieje.',
  WRONG_TYPE: 'Wartość niezgodna z typem atrybutu.',
  TOO_MANY_DECIMALS: 'Maksymalnie 4 miejsca po przecinku.',
  NUMBER_TOO_LARGE: 'Liczba jest za duża.',
  TOO_LONG: 'Wartość jest za długa.',
  DICTIONARY_VALUE_NOT_ALLOWED: 'Wartość spoza słownika atrybutu.',
  EMPTY: 'Brak produktów do zmiany.',
}

export function isFinished(status: BulkJobStatus | undefined): boolean {
  return status === 'DONE' || status === 'INTERRUPTED'
}

/** Wartość do podsumowania i raportu; `null` = „wyczyść”. */
export function formatValue(value: ValueJson | null | undefined): string {
  if (!value) return '(wyczyść wartość)'
  if (value.dictValueId !== undefined) return value.label ?? `#${value.dictValueId}`
  if (value.bool !== undefined) return value.bool ? 'Tak' : 'Nie'
  return value.number ?? value.text ?? ''
}
