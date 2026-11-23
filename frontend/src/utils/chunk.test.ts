import { describe, expect, it } from 'vitest'
import { computeChunks } from './chunk'

describe('computeChunks', () => {
  it('splits evenly', () => {
    expect(computeChunks(10, 5)).toEqual([
      { index: 0, start: 0, end: 5 },
      { index: 1, start: 5, end: 10 },
    ])
  })

  it('puts the remainder in the last chunk', () => {
    const chunks = computeChunks(11, 5)
    expect(chunks).toHaveLength(3)
    expect(chunks[2]).toEqual({ index: 2, start: 10, end: 11 })
  })

  it('returns a single chunk when file is smaller than chunk size', () => {
    expect(computeChunks(3, 5)).toEqual([{ index: 0, start: 0, end: 3 }])
  })

  it('returns one empty chunk for an empty file', () => {
    expect(computeChunks(0, 5)).toEqual([{ index: 0, start: 0, end: 0 }])
  })

  it('rejects invalid chunk size', () => {
    expect(() => computeChunks(10, 0)).toThrow()
  })
})
