export interface ChunkRange {
  index: number
  start: number
  end: number // exclusive
}

/** Splits a file of `size` bytes into ranges of at most `chunkSize` bytes. A 0-byte file yields one empty chunk. */
export function computeChunks(size: number, chunkSize: number): ChunkRange[] {
  if (chunkSize <= 0) throw new Error('chunkSize must be > 0')
  if (size < 0) throw new Error('size must be >= 0')
  const count = Math.max(1, Math.ceil(size / chunkSize))
  return Array.from({ length: count }, (_, index) => {
    const start = index * chunkSize
    return { index, start, end: Math.min(start + chunkSize, size) }
  })
}
