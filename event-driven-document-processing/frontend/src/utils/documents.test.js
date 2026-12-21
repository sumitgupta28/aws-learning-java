import { describe, expect, it } from 'vitest'
import { formatBytes, isInFlight, validateFile } from './documents'

describe('document utilities', () => {
  it('formats byte sizes', () => {
    expect(formatBytes(1024)).toBe('1.0 KB')
    expect(formatBytes(2 * 1024 * 1024)).toBe('2.0 MB')
  })

  it('recognizes only pending and processing states as active', () => {
    expect(isInFlight({ status: 'PENDING' })).toBe(true)
    expect(isInFlight({ status: 'PROCESSING' })).toBe(true)
    expect(isInFlight({ status: 'COMPLETED' })).toBe(false)
  })

  it('enforces supported file constraints', () => {
    expect(validateFile(new File(['x'], 'photo.png', { type: 'image/png' }))).toBe('')
    expect(validateFile(new File([], 'empty.pdf', { type: 'application/pdf' })))
      .toBe('The selected file is empty.')
  })
})
