export type UploadMethod = 'MULTIPART' | 'CHUNKED' | 'PRESIGNED' | 'PRESIGNED_MULTIPART'

export interface UploadResult {
  key: string
  size: number
  method: UploadMethod
}

export interface StoredFile {
  key: string
  size: number
  lastModified: string
}

export interface Progress {
  loaded: number
  total: number
  /** Only set for chunked / part-based uploads. */
  chunk?: { current: number; total: number }
}

export type ProgressHandler = (p: Progress) => void
