import { describe, expect, it } from 'vitest'
import { FLOCI_SINGLE_PUT_MAX, MULTIPART_MAX, S3_OBJECT_MAX, S3_SINGLE_PUT_MAX, checkSize } from './limits'

const GB = 1024 ** 3
const MP4_2_73_GB = Math.round(2.73 * GB)

describe('checkSize', () => {
  it('blocks multipart above the backend limit', () => {
    expect(checkSize('MULTIPART', MULTIPART_MAX)).toBeNull()
    expect(checkSize('MULTIPART', MULTIPART_MAX + 1)?.level).toBe('error')
  })

  it('warns for single-PUT methods between the Floci and S3 limits', () => {
    expect(checkSize('PRESIGNED', FLOCI_SINGLE_PUT_MAX)).toBeNull()
    expect(checkSize('PRESIGNED', MP4_2_73_GB)?.level).toBe('warning')
    expect(checkSize('CHUNKED', MP4_2_73_GB)?.level).toBe('warning')
  })

  it('blocks single-PUT methods above 5 GB', () => {
    expect(checkSize('PRESIGNED', S3_SINGLE_PUT_MAX + 1)?.level).toBe('error')
    expect(checkSize('CHUNKED', S3_SINGLE_PUT_MAX + 1)?.level).toBe('error')
  })

  it('accepts large files for pre-signed multipart up to 5 TB', () => {
    expect(checkSize('PRESIGNED_MULTIPART', MP4_2_73_GB)).toBeNull()
    expect(checkSize('PRESIGNED_MULTIPART', S3_OBJECT_MAX + 1)?.level).toBe('error')
  })
})
