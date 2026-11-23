import { describe, expect, it } from 'vitest'
import { relativeTime, shortId, statusClass } from './format'

const NOW_MS = 1_800_000_000_000

describe('relativeTime', () => {
  it('shows future times', () => {
    expect(relativeTime(NOW_MS / 1000 + 42, NOW_MS)).toBe('in 42s')
    expect(relativeTime(NOW_MS / 1000 + 75, NOW_MS)).toBe('in 1m 15s')
  })

  it('shows past times', () => {
    expect(relativeTime(NOW_MS / 1000 - 30, NOW_MS)).toBe('30s ago')
  })

  it('treats about-now as due', () => {
    expect(relativeTime(NOW_MS / 1000, NOW_MS)).toBe('due now')
  })
})

describe('helpers', () => {
  it('shortens ids', () => {
    expect(shortId('0123456789abcdef')).toBe('01234567')
  })

  it('maps status to css class', () => {
    expect(statusClass('DEAD')).toBe('status status-dead')
  })
})
