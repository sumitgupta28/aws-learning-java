import { api } from './client'
import type { ProgressHandler, UploadResult } from './types'
import { computeChunks } from '../utils/chunk'
import { withRetry } from '../utils/retry'

/**
 * Option 2: custom chunk protocol.
 * init -> PUT each chunk (sequential, retried) -> complete (server assembles and stores in S3).
 */
export async function uploadChunked(
  file: File,
  chunkSize: number,
  onProgress: ProgressHandler,
): Promise<UploadResult> {
  const chunks = computeChunks(file.size, chunkSize)
  const { data: init } = await api.post<{ uploadId: string }>('/uploads/chunked/init', {
    fileName: file.name,
    fileSize: file.size,
    contentType: file.type || 'application/octet-stream',
    totalChunks: chunks.length,
  })

  let sent = 0
  for (const c of chunks) {
    const blob = file.slice(c.start, c.end)
    await withRetry(() =>
      api.put(`/uploads/chunked/${init.uploadId}/chunks/${c.index}`, blob, {
        headers: { 'Content-Type': 'application/octet-stream' },
        onUploadProgress: (e) =>
          onProgress({
            loaded: sent + e.loaded,
            total: file.size,
            chunk: { current: c.index + 1, total: chunks.length },
          }),
      }),
    )
    sent += c.end - c.start
    onProgress({ loaded: sent, total: file.size, chunk: { current: c.index + 1, total: chunks.length } })
  }

  const { data } = await api.post<UploadResult>(`/uploads/chunked/${init.uploadId}/complete`)
  return data
}
