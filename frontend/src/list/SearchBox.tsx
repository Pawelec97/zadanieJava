import { TextInput } from '@mantine/core'
import { useDebouncedValue } from '@mantine/hooks'
import { useEffect, useState } from 'react'
import { queryProblem } from './listParams'

interface Props {
  /** Fraza z adresu strony (źródło prawdy). */
  value: string | undefined
  /** Zatwierdzenie frazy do adresu — wywoływane po przerwie w pisaniu. */
  onCommit: (q: string | undefined) => void
  /** Błąd z backendu dla parametru `q` (np. EAN_TOO_LONG). */
  serverError?: string
}

const DEBOUNCE_MS = 300

/**
 * Pole wyszukiwania: lokalny tekst dla płynnego pisania, do adresu trafia po ~300 ms przerwy
 * (FR-015) — bez zapytania i wpisu w historii na każdy znak. Frazy za krótkie nie są wysyłane.
 */
function SearchBox({ value, onCommit, serverError }: Props) {
  const [text, setText] = useState(value ?? '')
  const [debounced] = useDebouncedValue(text, DEBOUNCE_MS)

  // Fraza zmieniona z zewnątrz (wstecz/dalej, link) → pokaż ją w polu. Wzorzec „stan z propsów
  // w trakcie renderu” zamiast efektu — bez dodatkowego renderu.
  const [lastValue, setLastValue] = useState(value)
  if (value !== lastValue) {
    setLastValue(value)
    if ((value ?? '') !== text.trim()) setText(value ?? '')
  }

  const trimmed = debounced.trim()
  const problem = trimmed ? queryProblem(trimmed) : undefined
  // Debounce „dogonił” pole. Bez tego po „wstecz” stara, opóźniona fraza wróciłaby do adresu.
  const settled = trimmed === text.trim()

  useEffect(() => {
    const next = trimmed || undefined
    if (settled && next !== value && !problem) onCommit(next)
  }, [settled, trimmed, problem, value, onCommit])

  return (
    <TextInput
      label="Szukaj"
      placeholder="Fragment nazwy, EAN albo prefiks EAN (7–12 cyfr)"
      value={text}
      onChange={(event) => setText(event.currentTarget.value)}
      description={problem}
      error={serverError}
      w={420}
    />
  )
}

export default SearchBox
