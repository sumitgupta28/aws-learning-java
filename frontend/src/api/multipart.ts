import { api } from './client'
import type { ProgressHandler, UploadResult } from './types'

/** Option 1: one multipart/form-data request; the server streams the file to S3. */
export async function uploadMultipart(file: File, onProgress: ProgressHandler): Promise<UploadResult> {
  const form = new FormData()
  form.append('file', file)
  const { data } = await api.post<UploadResult>('/uploads/multipart', form, {
    onUploadProgress: (e) => onProgress({ loaded: e.loaded, total: e.total ?? file.size }),
  })
  return data
}
