import { describe, expect, it } from 'vitest'
import { filterParams, type ListState, parseListParams, queryProblem, toSearchParams, updateList } from './listParams'

const parse = (query: string) => parseListParams(new URLSearchParams(query))

describe('parseListParams / toSearchParams', () => {
  it('round-trips every parameter (link restores the view)', () => {
    const state: ListState = {
      q: 'harry',
      categoryId: 12,
      status: 'DRAFT',
      attributeId: 5,
      valueId: 1017,
      sort: 'name',
      dir: 'desc',
      page: 3,
      size: 100,
    }
    const restored = parseListParams(toSearchParams(state))
    expect(restored.warnings).toEqual([])
    expect(restored.state).toEqual(state)
  })

  it('uses defaults and keeps them out of the link', () => {
    const { state, warnings } = parse('')
    expect(warnings).toEqual([])
    expect(state).toMatchObject({ sort: 'modifiedAt', dir: 'desc', page: 1, size: 50 })
    expect(toSearchParams(state).toString()).toBe('')
    expect(toSearchParams({ ...state, sort: 'name', dir: 'asc' }).toString()).toBe('sort=name')
  })

  it('drops invalid values with a warning instead of failing', () => {
    const { state, warnings } = parse(
      'sort=ean&dir=up&page=-2&size=33&status=SOLD&categoryId=abc&q=ab&attributeId=5',
    )
    expect(state).toMatchObject({ sort: 'modifiedAt', dir: 'desc', page: 1, size: 50 })
    expect(state.status).toBeUndefined()
    expect(state.categoryId).toBeUndefined()
    expect(state.q).toBeUndefined()
    expect(state.attributeId).toBeUndefined()
    expect(warnings).toHaveLength(8)
  })

  it('treats a blank phrase as no phrase', () => {
    const { state, warnings } = parse('q=%20%20%20')
    expect(state.q).toBeUndefined()
    expect(warnings).toEqual([])
  })
})

describe('queryProblem', () => {
  it('accepts name fragments of 3+ characters and EAN prefixes of 7–13 digits', () => {
    expect(queryProblem('ota')).toBeUndefined()
    expect(queryProblem('5901234')).toBeUndefined()
    expect(queryProblem('5901234123457')).toBeUndefined()
    expect(queryProblem('123')).toBeUndefined() // krótkie cyfry = fragment nazwy
  })

  it('rejects too short phrases and too long EANs', () => {
    expect(queryProblem('ab')).toBeDefined()
    expect(queryProblem('12')).toBeDefined()
    expect(queryProblem('59012341234570')).toBe('EAN ma 13 cyfr.')
  })
})

describe('updateList', () => {
  const base: ListState = { sort: 'modifiedAt', dir: 'desc', page: 4, size: 50 }

  it('resets to page 1 when a filter or sorting changes', () => {
    expect(updateList(base, { status: 'ACTIVE' }).page).toBe(1)
    expect(updateList(base, { sort: 'name', dir: 'asc' }).page).toBe(1)
    expect(updateList(base, { size: 100 }).page).toBe(1)
  })

  it('keeps the requested page when only the page changes', () => {
    expect(updateList(base, { page: 7 }).page).toBe(7)
  })
})

describe('filterParams', () => {
  it('keeps filters and drops sorting and paging', () => {
    const state: ListState = { q: 'kot', categoryId: 7, status: 'DRAFT', sort: 'name', dir: 'desc', page: 3, size: 100 }
    expect(filterParams(state)).toBe('q=kot&categoryId=7&status=DRAFT')
  })

  it('is the same for different pages and sort orders of one filter', () => {
    const base: ListState = { categoryId: 7, sort: 'modifiedAt', dir: 'desc', page: 1, size: 50 }
    expect(filterParams({ ...base, page: 5, sort: 'name', dir: 'asc' })).toBe(filterParams(base))
  })
})
