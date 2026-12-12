import { describe, expect, it } from 'vitest'
import { buildParams } from './client'

describe('buildParams', () => {
  it('includes shared filters and strategy parameters while omitting empty values', () => {
    const params = buildParams(
      { search: 'customer@example.com', category: 'CLOUD', status: '', size: 20 },
      { limit: 20, cursor: null, offset: 90000 },
    )

    expect(params.get('search')).toBe('customer@example.com')
    expect(params.get('category')).toBe('CLOUD')
    expect(params.has('status')).toBe(false)
    expect(params.get('cursor')).toBeNull()
    expect(params.get('offset')).toBe('90000')
  })
})
