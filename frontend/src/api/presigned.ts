import axios from 'axios'
import { api } from './client'
import type { ProgressHandler, UploadResult } from './types'

interface PresignResponse {
  uploadUrl: string
  key: string
  contentType: string
  expiresAt: string
}

/**
 * Option 3: ask the server for a pre-signed URL, PUT the file straight to S3
 * (bytes never pass through the backend), then ask the server to confirm.
 */
export async function uploadPresigned(file: File, onProgress: ProgressHandler): Promise<UploadResult> {
  const { data: presign } = await api.post<PresignResponse>('/uploads/presigned', {
    fileName: file.name,
    contentType: file.type || 'application/octet-stream',
  })

  // Plain axios (not the /api instance). Content-Type must match what was signed.
  await axios.put(presign.uploadUrl, file, {
    headers: { 'Content-Type': presign.contentType },
    onUploadProgress: (e) => onProgress({ loaded: e.loaded, total: e.total ?? file.size }),
  })

  const { data } = await api.post<UploadResult>('/uploads/presigned/confirm', { key: presign.key })
  return data
}
