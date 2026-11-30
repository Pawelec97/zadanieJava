import { describe, expect, it } from 'vitest'
import type { AttributeFieldDef } from '../api'
import {
  buildPayload,
  completeness,
  EMPTY_FORM,
  groupByOrigin,
  hasChanges,
  isFilled,
  isValidEan13,
  parseDecimal,
  removedOnCategoryChange,
  toFormValues,
} from './productForm'

const field = (attributeId: number, type: AttributeFieldDef['type'], required = true, multiValue = false): AttributeFieldDef => ({
  attributeId,
  code: `A${attributeId}`,
  name: `Atrybut ${attributeId}`,
  type,
  multiValue,
  required,
  dictionaryId: type === 'DICTIONARY' ? 1 : null,
  originCategoryId: 1,
  originCategoryName: 'Kategoria',
})

describe('isFilled — ta sama reguła co AttributeValueRules (backend)', () => {
  it('treats false and 0 as filled', () => {
    expect(isFilled(['false'])).toBe(true)
    expect(isFilled(['0'])).toBe(true)
    expect(isFilled(['a'])).toBe(true)
  })

  it('treats empty, whitespace (also non-breaking space) and no values as not filled', () => {
    expect(isFilled([''])).toBe(false)
    expect(isFilled(['   \t'])).toBe(false)
    expect(isFilled([' '])).toBe(false)
    expect(isFilled([])).toBe(false)
    expect(isFilled(undefined)).toBe(false)
  })

  it('multi-value is filled when any element is filled', () => {
    expect(isFilled([' ', '  '])).toBe(false)
    expect(isFilled([' ', 'Kowalski'])).toBe(true)
  })
})

describe('completeness', () => {
  it('counts only required fields of the category', () => {
    const fields = [field(1, 'BOOLEAN'), field(2, 'NUMBER'), field(3, 'TEXT'), field(4, 'TEXT', false)]
    expect(completeness(fields, { '1': ['false'], '2': ['0'], '3': ['  '], '4': ['x'] })).toEqual({ filled: 2, total: 3 })
    expect(completeness([field(1, 'TEXT', false)], {})).toEqual({ filled: 0, total: 0 })
  })
})

describe('parseDecimal', () => {
  it('accepts comma or dot and normalizes to dot', () => {
    expect(parseDecimal('12,5')).toEqual({ ok: true, value: '12.5' })
    expect(parseDecimal(' -3.1416 ')).toEqual({ ok: true, value: '-3.1416' })
    expect(parseDecimal('1,50000')).toEqual({ ok: true, value: '1.50000' }) // zera na końcu nie liczą się do skali
  })

  it('rejects more than 4 decimals, letters and too many integer digits', () => {
    expect(parseDecimal('1,23456').ok).toBe(false)
    expect(parseDecimal('abc').ok).toBe(false)
    expect(parseDecimal('1 000').ok).toBe(false)
    expect(parseDecimal('1234567890123456').ok).toBe(false)
  })
})

describe('isValidEan13', () => {
  it('checks length and check digit, keeps leading zeros', () => {
    expect(isValidEan13('5901234123457')).toBe(true)
    expect(isValidEan13('0012345678905')).toBe(true)
    expect(isValidEan13('5901234123458')).toBe(false)
    expect(isValidEan13('590123412345')).toBe(false)
  })
})

describe('buildPayload', () => {
  it('sends only attributes of the current category, skips empty values, numbers as decimal text', () => {
    const fields = [field(1, 'TEXT', true, true), field(2, 'NUMBER'), field(3, 'BOOLEAN', false), field(4, 'DICTIONARY', false)]
    const payload = buildPayload(
      {
        ...EMPTY_FORM,
        ean: ' 5901234123457 ',
        name: ' Książka ',
        categoryId: '23',
        attributes: { '1': ['Kowalski', '  ', 'Nowak'], '2': ['12,5'], '3': ['false'], '4': ['1017'], '99': ['spoza kategorii'] },
      },
      fields,
      7,
    )
    expect(payload).toEqual({
      version: 7,
      ean: '5901234123457',
      name: 'Książka',
      categoryId: 23,
      status: 'DRAFT',
      attributes: {
        '1': [{ text: 'Kowalski' }, { text: 'Nowak' }],
        '2': [{ number: '12.5' }],
        '3': [{ bool: false }],
        '4': [{ dictValueId: 1017 }],
      },
    })
  })
})

describe('removedOnCategoryChange', () => {
  it('lists filled attributes that the new category does not have', () => {
    const attributes = { '1': ['Kowalski'], '2': ['5'], '3': [''] }
    expect(removedOnCategoryChange(attributes, [field(1, 'TEXT')])).toEqual(['2'])
    expect(removedOnCategoryChange(attributes, [field(1, 'TEXT'), field(2, 'NUMBER')])).toEqual([])
  })
})

describe('hasChanges', () => {
  const loaded = { ...EMPTY_FORM, ean: '5901234123457', name: 'K', categoryId: '1', attributes: { '1': ['a'], '2': [] } }

  it('ignores empty fields and extra keys left by another category', () => {
    expect(hasChanges({ ...loaded, attributes: { '1': ['a'], '7': [], '8': ['  '] } }, loaded)).toBe(false)
  })

  it('detects real changes', () => {
    expect(hasChanges({ ...loaded, name: 'L' }, loaded)).toBe(true)
    expect(hasChanges({ ...loaded, attributes: { '1': ['a', 'b'] } }, loaded)).toBe(true)
    expect(hasChanges({ ...loaded, categoryId: '2' }, loaded)).toBe(true)
  })
})

describe('toFormValues', () => {
  it('maps read model to form state with dictionary labels and comma decimals', () => {
    const { values, labels } = toFormValues({
      id: 1, ean: '5901234123457', name: 'K', status: 'ACTIVE', version: 3, categoryId: 23, categoryPath: 'A > B',
      requiredFilled: 1, requiredTotal: 1, modifiedAt: '2026-11-29T00:00:00Z',
      attributes: [
        { attributeId: 2, values: [{ number: '12.5' }] },
        { attributeId: 3, values: [{ bool: false }] },
        { attributeId: 4, values: [{ dictValueId: 1017, label: 'Znak' }] },
      ],
    })
    expect(values.attributes).toEqual({ '2': ['12,5'], '3': ['false'], '4': ['1017'] })
    expect(values.categoryId).toBe('23')
    expect(labels).toEqual({ '1017': 'Znak' })
  })
})

describe('groupByOrigin', () => {
  it('grupuje pola wg kategorii pochodzenia, zachowując kolejność z backendu', () => {
    const fromRoot = { ...field(1, 'TEXT'), originCategoryId: 10, originCategoryName: 'Dom' }
    const fromLeaf = { ...field(2, 'NUMBER'), originCategoryId: 20, originCategoryName: 'Lampy' }
    const fromRoot2 = { ...field(3, 'BOOLEAN', false), originCategoryId: 10, originCategoryName: 'Dom' }

    expect(groupByOrigin([fromRoot, fromRoot2, fromLeaf])).toEqual([
      { categoryId: 10, categoryName: 'Dom', fields: [fromRoot, fromRoot2] },
      { categoryId: 20, categoryName: 'Lampy', fields: [fromLeaf] },
    ])
  })
})
