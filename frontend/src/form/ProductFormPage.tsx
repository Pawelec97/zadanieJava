import { zodResolver } from '@hookform/resolvers/zod'
import {
  Alert,
  Badge,
  Button,
  Container,
  Fieldset,
  Group,
  Loader,
  Modal,
  Paper,
  SegmentedControl,
  Select,
  SimpleGrid,
  Stack,
  Text,
  TextInput,
  Title,
} from '@mantine/core'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Controller, type Resolver, useForm, useWatch } from 'react-hook-form'
import { useBlocker, useLocation, useNavigate, useParams } from 'react-router'
import { z } from 'zod'
import {
  ApiError,
  type AttributeFieldDef,
  type CategoryOption,
  fetchJson,
  type ProductDetails,
  sendJson,
} from '../api'
import AttributeField from './AttributeField'
import {
  buildPayload,
  completeness,
  EMPTY_FORM,
  groupByOrigin,
  hasChanges,
  type FormValues,
  isFilled,
  isValidEan13,
  NAME_MAX,
  parseDecimal,
  removedOnCategoryChange,
  TEXT_MAX,
  toFormValues,
} from './productForm'

/** Kody błędów backendu (ProductValidator, contracts/api.md 003) → komunikaty przy polach. */
const ERROR_MESSAGES: Record<string, string> = {
  REQUIRED: 'Pole wymagane',
  TOO_LONG: 'Za długa wartość',
  INVALID: 'Nieprawidłowy EAN-13 (13 cyfr z poprawną cyfrą kontrolną)',
  DUPLICATE: 'Ten EAN ma już inny produkt',
  NOT_FOUND: 'Nie istnieje',
  NOT_LEAF: 'Produkt można przypisać tylko do kategorii bez podkategorii',
  REQUIRED_FOR_ACTIVE: 'Wymagane dla produktu aktywnego',
  WRONG_TYPE: 'Nieprawidłowa wartość',
  TOO_MANY_DECIMALS: 'Maksymalnie 4 miejsca po przecinku',
  NUMBER_TOO_LARGE: 'Liczba jest za duża',
  SINGLE_VALUE: 'Tylko jedna wartość',
  DICTIONARY_VALUE_NOT_ALLOWED: 'Wartość spoza słownika atrybutu',
  ATTRIBUTE_NOT_IN_CATEGORY: 'Atrybut nie należy do kategorii',
}

/**
 * Walidacja formularza = te reguły backendu, które da się sprawdzić bez bazy (Clarifications Q3, FR-007a):
 * format i wymagalność. Duplikat EAN, wersja i przynależność do słownika — tylko backend.
 */
function buildSchema(fields: AttributeFieldDef[]) {
  return z
    .object({
      ean: z.string().refine((v) => isValidEan13(v.trim()), ERROR_MESSAGES.INVALID),
      name: z.string().trim().min(1, ERROR_MESSAGES.REQUIRED).max(NAME_MAX, ERROR_MESSAGES.TOO_LONG),
      categoryId: z.string().nullable().refine((v) => v !== null, 'Wybierz kategorię'),
      status: z.enum(['DRAFT', 'ACTIVE']),
      // Pole bez żadnej wartości ma w formularzu `undefined` — to „brak wartości”, nie błąd typu.
      attributes: z.record(z.string(), z.array(z.string()).optional()),
    })
    .superRefine((form, ctx) => {
      for (const field of fields) {
        const id = String(field.attributeId)
        const values = (form.attributes[id] ?? []).filter((v) => isFilled([v]))
        const issue = (message: string) => ctx.addIssue({ code: 'custom', message, path: ['attributes', id] })
        if (!field.multiValue && values.length > 1) issue(ERROR_MESSAGES.SINGLE_VALUE)
        if (field.type === 'NUMBER') {
          const bad = values.map(parseDecimal).find((r) => !r.ok)
          if (bad && !bad.ok) issue(bad.error)
        }
        if (field.type === 'TEXT' && values.some((v) => v.length > TEXT_MAX)) issue(ERROR_MESSAGES.TOO_LONG)
        if (form.status === 'ACTIVE' && field.required && values.length === 0) issue(ERROR_MESSAGES.REQUIRED_FOR_ACTIVE)
      }
    })
}

function ProductFormPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const isNew = id === undefined
  // Po utworzeniu produktu przechodzimy pod adres jego edycji — potwierdzenie jedzie w stanie nawigacji.
  const [saved, setSaved] = useState(() => Boolean((location.state as { saved?: boolean } | null)?.saved))
  const [addedLabels, setAddedLabels] = useState<Record<string, string>>({})

  const product = useQuery({
    queryKey: ['product', id],
    queryFn: ({ signal }) => fetchJson<ProductDetails>(`/api/products/${id}`, signal),
    enabled: !isNew,
  })
  const categories = useQuery({
    queryKey: ['categories'],
    queryFn: ({ signal }) => fetchJson<CategoryOption[]>('/api/categories', signal),
    staleTime: Infinity,
  })

  // Definicje pól bieżącej kategorii — resolver czyta je przez ref, bo schemat zależy od kategorii.
  const fieldsRef = useRef<AttributeFieldDef[]>([])
  // Schemat dopuszcza brak listy (undefined), FormValues zawsze ją ma — rzutowanie tylko na typ resolvera.
  const resolver: Resolver<FormValues> = (values, context, options) =>
    (zodResolver(buildSchema(fieldsRef.current)) as unknown as Resolver<FormValues>)(values, context, options)
  const form = useForm<FormValues>({ defaultValues: EMPTY_FORM, resolver })
  const { control, handleSubmit, reset, setError, formState } = form

  const categoryId = useWatch({ control, name: 'categoryId' })
  const attributes = useWatch({ control, name: 'attributes' })
  const status = useWatch({ control, name: 'status' })

  const fields = useQuery({
    queryKey: ['categoryAttributes', categoryId],
    queryFn: ({ signal }) => fetchJson<AttributeFieldDef[]>(`/api/categories/${categoryId}/attributes`, signal),
    enabled: categoryId !== null,
    staleTime: Infinity,
  })
  const fieldDefs = useMemo(() => fields.data ?? [], [fields.data])
  useEffect(() => {
    fieldsRef.current = fieldDefs
  }, [fieldDefs])

  // Definicje wszystkich widzianych kategorii — nazwy i typy atrybutów, które znikną po zmianie kategorii.
  const [knownFields, setKnownFields] = useState<Record<string, AttributeFieldDef>>({})
  const [lastFields, setLastFields] = useState(fields.data)
  if (fields.data !== lastFields) {
    setLastFields(fields.data)
    if (fields.data) {
      setKnownFields((current) => ({
        ...current,
        ...Object.fromEntries(fields.data.map((f) => [String(f.attributeId), f])),
      }))
    }
  }
  const fieldsReady = categoryId === null || (fields.isSuccess && !fields.isFetching)

  // Dane produktu z serwera (pierwsze wczytanie, zapis) → stan formularza.
  const loaded = useMemo(() => (product.data ? toFormValues(product.data) : undefined), [product.data])
  const resetFrom = useCallback(
    (values: FormValues) => {
      // Każde znane pole dostaje listę (pustą, gdy brak wartości) — inaczej pole bez wartości dokłada do stanu
      // klucz z `undefined`, którego nie ma w wartościach domyślnych, i formularz wygląda na zmieniony po zapisie.
      const empty = Object.fromEntries(fieldsRef.current.map((f) => [String(f.attributeId), [] as string[]]))
      reset({ ...values, attributes: { ...empty, ...values.attributes } })
    },
    [reset],
  )
  useEffect(() => {
    if (loaded) resetFrom(loaded.values)
  }, [loaded, resetFrom])

  // Konflikt (US3, Clarifications Q1): wpisane dane zostają w polach, zapis zablokowany do wczytania aktualnej wersji.
  const [conflict, setConflict] = useState(false)
  const [confirmReload, setConfirmReload] = useState(false)
  const reloadCurrent = async () => {
    const fresh = await product.refetch()
    if (fresh.data) resetFrom(toFormValues(fresh.data).values)
    setConfirmReload(false)
    setConflict(false)
  }
  const labels = useMemo(() => ({ ...loaded?.labels, ...addedLabels }), [loaded, addedLabels])

  const progress = completeness(fieldDefs, attributes ?? {})
  // „Zmienione” wg treści (hasChanges), nie wg flagi RHF — powrót do poprzedniej kategorii to brak zmian.
  const currentValues = useWatch({ control }) as FormValues
  const changed = hasChanges(currentValues, loaded?.values ?? EMPTY_FORM)

  /** FR-011: wartości atrybutów spoza bieżącej kategorii — zostają w stanie (powrót przywraca), znikną przy zapisie. */
  const removed = fieldsReady ? removedOnCategoryChange(attributes ?? {}, fieldDefs) : []
  const describe = (id: string) => {
    const def = knownFields[id]
    const values = (attributes?.[id] ?? []).filter((v) => isFilled([v]))
    const shown = values.map((v) =>
      def?.type === 'DICTIONARY' ? (labels[v] ?? `#${v}`) : def?.type === 'BOOLEAN' ? (v === 'true' ? 'Tak' : 'Nie') : v,
    )
    return `${def?.name ?? `Atrybut ${id}`} = ${shown.join(', ')}`
  }

  const save = useMutation({
    mutationFn: (values: FormValues) =>
      isNew
        ? sendJson<ProductDetails>('/api/products', 'POST', buildPayload(values, fieldDefs))
        : sendJson<ProductDetails>(`/api/products/${id}`, 'PUT', buildPayload(values, fieldDefs, product.data?.version)),
    onSuccess: (result) => {
      queryClient.setQueryData(['product', String(result.id)], result)
      queryClient.invalidateQueries({ queryKey: ['products'] })
      if (isNew) {
        // Formularz „czysty” przed nawigacją; replace — „wstecz” i odświeżenie nie tworzą drugiego produktu (FR-009).
        reset(toFormValues(result).values)
        leavingAfterSave.current = true
        navigate(`/products/${result.id}`, { replace: true, state: { saved: true } })
      } else {
        setSaved(true)
      }
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 400) applyServerErrors(error.errors)
      if (error instanceof ApiError && error.status === 409) setConflict(true)
    },
  })

  /** Błędy backendu (FR-008) → pola: `attributes.<kod>` lub `attributes.<id>` → `attributes.<id>`. */
  function applyServerErrors(errors: Record<string, string>) {
    for (const [key, code] of Object.entries(errors)) {
      const message = ERROR_MESSAGES[code] ?? code
      if (key.startsWith('attributes.')) {
        const ref = key.slice('attributes.'.length)
        const field = fieldDefs.find((f) => f.code === ref || String(f.attributeId) === ref)
        if (field) setError(`attributes.${field.attributeId}`, { message })
        else setError('root', { message: `${ref}: ${message}` })
      } else if (key === 'ean' || key === 'name' || key === 'categoryId' || key === 'status') {
        setError(key, { message })
      } else {
        setError('root', { message })
      }
    }
  }

  const goBack = () => (location.key !== 'default' ? navigate(-1) : navigate('/'))
  const leafCategories = (categories.data ?? []).filter((c) => c.leaf)

  // FR-010: niezapisane zmiany — nawigacja w aplikacji (useBlocker) i zamknięcie/odświeżenie karty (beforeunload).
  const leavingAfterSave = useRef(false)
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      changed && !leavingAfterSave.current && currentLocation.pathname !== nextLocation.pathname,
  )
  useEffect(() => {
    if (!changed) return
    const warn = (event: BeforeUnloadEvent) => event.preventDefault()
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [changed])

  if (product.isLoading) {
    return (
      <Container size="md" py="md">
        <Loader />
      </Container>
    )
  }

  if (product.isError && product.error instanceof ApiError && product.error.status === 404) {
    return (
      <Container size="md" py="md">
        <Alert color="red" title="Produkt nie istnieje" mb="md">
          Produkt o tym adresie nie istnieje albo został usunięty.
        </Alert>
        <Button onClick={() => navigate('/')}>Wróć do listy</Button>
      </Container>
    )
  }

  return (
    <Container size="md" py="md">
      <Group justify="space-between" mb="md">
        <Group>
          <Button variant="subtle" onClick={goBack}>
            ← Lista
          </Button>
          <Title order={2}>{isNew ? 'Nowy produkt' : (product.data?.name ?? 'Produkt')}</Title>
        </Group>
        <Badge size="lg" color={progress.filled === progress.total ? 'green' : 'orange'} variant="light">
          Kompletność {progress.filled}/{progress.total}
        </Badge>
      </Group>

      {saved && !changed && (
        <Alert color="green" mb="md" withCloseButton onClose={() => setSaved(false)}>
          Zapisano.
        </Alert>
      )}
      {formState.errors.root && <Alert color="red" mb="md">{formState.errors.root.message}</Alert>}
      {save.isError && !(save.error instanceof ApiError && [400, 409].includes(save.error.status)) && (
        <Alert color="red" mb="md">Nie udało się zapisać produktu.</Alert>
      )}
      {conflict && (
        <Alert color="orange" mb="md" title="Produkt został zmieniony w międzyczasie">
          <Text size="sm" mb="xs">
            Ktoś zapisał zmiany po otwarciu tego formularza. Twoje wpisane dane są nadal w polach — skopiuj to,
            czego potrzebujesz, i wczytaj aktualną wersję, żeby zapisać ponownie.
          </Text>
          <Button size="xs" color="orange" onClick={() => setConfirmReload(true)}>
            Wczytaj aktualną wersję
          </Button>
        </Alert>
      )}
      <Modal opened={blocker.state === 'blocked'} onClose={() => blocker.reset?.()} title="Niezapisane zmiany">
        <Text size="sm" mb="md">
          Masz niezapisane zmiany. Opuścić formularz i je utracić?
        </Text>
        <Group justify="flex-end">
          <Button variant="default" onClick={() => blocker.reset?.()}>
            Zostań
          </Button>
          <Button color="red" onClick={() => blocker.proceed?.()}>
            Opuść bez zapisu
          </Button>
        </Group>
      </Modal>
      <Modal opened={confirmReload} onClose={() => setConfirmReload(false)} title="Wczytać aktualną wersję?">
        <Text size="sm" mb="md">
          Twoje niezapisane zmiany w formularzu zostaną utracone.
        </Text>
        <Group justify="flex-end">
          <Button variant="default" onClick={() => setConfirmReload(false)}>
            Anuluj
          </Button>
          <Button color="orange" onClick={reloadCurrent} loading={product.isFetching}>
            Wczytaj
          </Button>
        </Group>
      </Modal>

      <form onSubmit={handleSubmit((values) => save.mutate(values))} noValidate>
        <Paper withBorder p="md" mb="md">
          <SimpleGrid cols={2}>
            <Controller
              control={control}
              name="ean"
              render={({ field, fieldState }) => (
                <TextInput label="EAN" withAsterisk {...field} error={fieldState.error?.message} ff="monospace" />
              )}
            />
            <Controller
              control={control}
              name="name"
              render={({ field, fieldState }) => (
                <TextInput label="Nazwa" withAsterisk {...field} error={fieldState.error?.message} />
              )}
            />
            <Controller
              control={control}
              name="categoryId"
              render={({ field, fieldState }) => (
                <Select
                  label="Kategoria"
                  withAsterisk
                  data={leafCategories.map((c) => ({ value: String(c.id), label: c.fullNamePath }))}
                  value={field.value}
                  onChange={field.onChange}
                  searchable
                  limit={100}
                  error={fieldState.error?.message}
                />
              )}
            />
            <Controller
              control={control}
              name="status"
              render={({ field }) => (
                <Stack gap={4}>
                  <Text size="sm" fw={500}>
                    Status
                  </Text>
                  <SegmentedControl data={['DRAFT', 'ACTIVE']} value={field.value} onChange={field.onChange} />
                </Stack>
              )}
            />
          </SimpleGrid>
        </Paper>

        <Paper withBorder p="md" mb="md">
          <Title order={4} mb="sm">
            Atrybuty kategorii
          </Title>
          {removed.length > 0 && (
            <Alert color="yellow" mb="md" title="Zostaną usunięte przy zapisie (nowa kategoria ich nie ma)">
              {removed.map((id) => (
                <div key={id}>{describe(id)}</div>
              ))}
              <Text size="xs" c="dimmed" mt={4}>
                Powrót do poprzedniej kategorii przed zapisem przywraca te wartości.
              </Text>
            </Alert>
          )}
          {fields.isPending && categoryId !== null && <Loader size="sm" />}
          <Stack gap="md">
            {groupByOrigin(fieldDefs).map((group) => {
              const own = String(group.categoryId) === categoryId
              return (
                <Fieldset
                  key={group.categoryId}
                  variant={own ? 'default' : 'filled'}
                  style={own ? { borderColor: 'var(--mantine-color-blue-4)' } : undefined}
                  legend={
                    <Group gap="xs">
                      <Text fw={600}>{group.categoryName}</Text>
                      <Badge size="xs" variant="light" color={own ? 'blue' : 'gray'}>
                        {own ? 'wybrana kategoria' : 'dziedziczone'}
                      </Badge>
                    </Group>
                  }
                >
                  <SimpleGrid cols={2}>
                    {group.fields.map((f) => (
                      <AttributeField
                        key={f.attributeId}
                        field={f}
                        control={control}
                        labels={labels}
                        onLabels={(more) => setAddedLabels((current) => ({ ...current, ...more }))}
                      />
                    ))}
                  </SimpleGrid>
                </Fieldset>
              )
            })}
          </Stack>
          {status === 'ACTIVE' && progress.filled < progress.total && (
            <Text c="orange" size="sm" mt="sm">
              Produkt aktywny wymaga wszystkich wymaganych atrybutów.
            </Text>
          )}
        </Paper>

        <Group justify="flex-end">
          <Button type="submit" loading={save.isPending} disabled={!changed || conflict || !fieldsReady}>
            Zapisz
          </Button>
        </Group>
      </form>
    </Container>
  )
}

export default ProductFormPage
