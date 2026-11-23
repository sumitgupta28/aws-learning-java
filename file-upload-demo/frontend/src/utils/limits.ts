import type { UploadMethod } from '../api/types'
import { formatBytes } from './format'

const MB = 1024 * 1024
const GB = 1024 * MB

/** Keep in sync with spring.servlet.multipart.max-request-size in backend/src/main/resources/application.yml. */
export const MULTIPART_MAX = 200 * MB
/** AWS S3 limit for a single PutObject request. */
export const S3_SINGLE_PUT_MAX = 5 * GB
/** Floci (local emulator) keeps each object in one Java array, so a single PUT above this is rejected (413). */
export const FLOCI_SINGLE_PUT_MAX = 2_147_483_639
/** AWS S3 maximum object size. */
export const S3_OBJECT_MAX = 5 * 1024 * GB

/** Human-readable size limit shown under each upload method. */
export const LIMIT_TEXT: Record<UploadMethod, string> = {
  MULTIPART: `Max ${formatBytes(MULTIPART_MAX)} per file (backend max request size).`,
  CHUNKED:
    `Each request is one chunk, but the backend stores the assembled file with a single S3 PUT: ` +
    `max ~2 GB on Floci, ${formatBytes(S3_SINGLE_PUT_MAX)} on AWS S3.`,
  PRESIGNED: `One S3 PUT for the whole file: max ~2 GB on Floci, ${formatBytes(S3_SINGLE_PUT_MAX)} on AWS S3.`,
  PRESIGNED_MULTIPART:
    `Up to 10,000 parts, max ${formatBytes(S3_OBJECT_MAX)} per file on AWS S3. Best choice for large files. ` +
    `On Floci, files over ~2 GB need FLOCI_STORAGE_SERVICES_S3_MODE=persistent.`,
}

export interface SizeCheck {
  /** `error` blocks the upload; `warning` lets it go ahead (it fails on Floci but works on AWS S3). */
  level: 'error' | 'warning'
  message: string
}

/** Returns a problem if `size` is too big for `method`, otherwise null. */
export function checkSize(method: UploadMethod, size: number): SizeCheck | null {
  const suggest = 'Use "Pre-signed multipart" instead.'
  switch (method) {
    case 'MULTIPART':
      return size > MULTIPART_MAX
        ? { level: 'error', message: `File is larger than ${formatBytes(MULTIPART_MAX)}; the backend would reject it with 413. ${suggest}` }
        : null
    case 'CHUNKED':
    case 'PRESIGNED':
      if (size > S3_SINGLE_PUT_MAX) {
        return { level: 'error', message: `File is larger than ${formatBytes(S3_SINGLE_PUT_MAX)}, the S3 single-PUT limit. ${suggest}` }
      }
      if (size > FLOCI_SINGLE_PUT_MAX) {
        return { level: 'warning', message: `File is larger than ~2 GB: Floci rejects this (413), AWS S3 accepts it. ${suggest}` }
      }
      return null
    case 'PRESIGNED_MULTIPART':
      return size > S3_OBJECT_MAX
        ? { level: 'error', message: `File is larger than ${formatBytes(S3_OBJECT_MAX)}, the S3 maximum object size.` }
        : null
  }
}
