import { describe, expect, it } from 'vitest'
import { shortId, statusClass, timeToPaid } from './format'

describe('timeToPaid', () => {
  const createdAt = '2026-01-01T00:00:00.000Z'

  it('is a dash while pending', () => {
    expect(timeToPaid({ status: 'PENDING', createdAt, updatedAt: createdAt })).toBe('–')
  })

  it('shows milliseconds under a second', () => {
    expect(timeToPaid({ status: 'PAID', createdAt, updatedAt: '2026-01-01T00:00:00.450Z' })).toBe('450 ms')
  })

  it('shows seconds otherwise', () => {
    expect(timeToPaid({ status: 'PAID', createdAt, updatedAt: '2026-01-01T00:00:02.340Z' })).toBe('2.3 s')
  })
})

describe('helpers', () => {
  it('shortens ids', () => {
    expect(shortId('0123456789abcdef')).toBe('01234567')
  })

  it('maps status to css class', () => {
    expect(statusClass('PAID')).toBe('status status-paid')
  })
})
