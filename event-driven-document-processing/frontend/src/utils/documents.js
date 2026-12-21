const allowedTypes = new Set(['image/png', 'image/jpeg', 'application/pdf'])
export const maxDocumentSize = 25 * 1024 * 1024

export function validateFile(file) {
  if (!file) return 'Choose a PNG, JPEG, or PDF file.'
  if (!allowedTypes.has(file.type)) return 'Only PNG, JPEG, and PDF files are supported.'
  if (file.size <= 0) return 'The selected file is empty.'
  if (file.size > maxDocumentSize) return 'The selected file exceeds the 25 MB limit.'
  return ''
}

export function formatBytes(bytes = 0) {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

export function formatTimestamp(value) {
  if (!value) return '—'
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

export function isInFlight(document) {
  return document.status === 'PENDING' || document.status === 'PROCESSING'
}
