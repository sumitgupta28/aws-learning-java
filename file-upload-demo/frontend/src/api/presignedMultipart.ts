import axios from 'axios'
import { api } from './client'
import type { ProgressHandler, UploadResult } from './types'
import { withRetry } from '../utils/retry'

interface InitResponse {
  uploadId: string
  key: string
  contentType: string
  partSize: number
  parts: { partNumber: number; url: string }[]
  expiresAt: string
}

interface CompletedPart {
  partNumber: number
  eTag: string
}

/** Parts uploaded at the same time. Browsers allow ~6 connections per host, so keep this below that. */
const CONCURRENCY = 4

/**
 * Option 4: S3 native multipart upload with pre-signed part URLs.
 * init (server creates the upload, signs one URL per part) -> PUT parts straight to S3 in parallel,
 * collecting each part's ETag -> complete (server stitches the parts). On failure, abort so S3 drops the parts.
 */
export async function uploadPresignedMultipart(file: File, onProgress: ProgressHandler): Promise<UploadResult> {
  const { data: init } = await api.post<InitResponse>('/uploads/presigned-multipart/init', {
    fileName: file.name,
    contentType: file.type || 'application/octet-stream',
    fileSize: file.size,
  })

  const total = init.parts.length
  const loadedByPart = new Array<number>(total).fill(0)
  const completed: CompletedPart[] = []
  const report = () =>
    onProgress({
      loaded: loadedByPart.reduce((a, b) => a + b, 0),
      total: file.size,
      chunk: { current: completed.length, total },
    })

  let next = 0
  let failed = false
  async function worker() {
    while (!failed && next < total) {
      const i = next++
      const { partNumber, url } = init.parts[i]
      const start = (partNumber - 1) * init.partSize
      const blob = file.slice(start, Math.min(start + init.partSize, file.size))
      const res = await withRetry(() => {
        loadedByPart[i] = 0
        // Plain axios (not the /api instance): the URL points straight at S3.
        return axios.put(url, blob, {
          onUploadProgress: (e) => {
            loadedByPart[i] = e.loaded
            report()
          },
        })
      })
      const eTag = res.headers['etag'] as string | undefined
      if (!eTag) {
        throw new Error('S3 response has no ETag header; the bucket CORS rule must expose "ETag"')
      }
      loadedByPart[i] = blob.size
      completed.push({ partNumber, eTag })
      report()
    }
  }

  // Wait for every worker to stop (not just the first failure) so no part PUT is still in flight when we abort.
  const results = await Promise.allSettled(
    Array.from({ length: Math.min(CONCURRENCY, total) }, () =>
      worker().catch((err) => {
        failed = true
        throw err
      }),
    ),
  )
  const failure = results.find((r): r is PromiseRejectedResult => r.status === 'rejected')
  if (failure) {
    // Best effort: an abort failure must not hide the original error.
    await api.post('/uploads/presigned-multipart/abort', { key: init.key, uploadId: init.uploadId }).catch(() => {})
    throw failure.reason
  }

  const { data } = await api.post<UploadResult>('/uploads/presigned-multipart/complete', {
    key: init.key,
    uploadId: init.uploadId,
    parts: completed,
  })
  return data
}
