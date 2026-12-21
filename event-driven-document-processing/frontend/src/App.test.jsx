import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { api } from './services/api'
import { uploadToPresignedUrl } from './services/upload'

vi.mock('./services/api', () => ({
  api: { get: vi.fn(), post: vi.fn(), delete: vi.fn() },
  errorMessage: () => 'Request failed',
}))

vi.mock('./services/upload', () => ({
  uploadToPresignedUrl: vi.fn(),
}))

const completedDocument = {
  documentId: 'document-1',
  fileName: 'invoice.pdf',
  contentType: 'application/pdf',
  sizeBytes: 2048,
  status: 'COMPLETED',
  processedKey: 'processed/document-1/invoice-metadata.txt',
  thumbnailKey: null,
  metadata: { pageCount: '3' },
  errorMessage: null,
  createdAt: '2026-12-20T12:00:00Z',
  updatedAt: '2026-12-20T12:00:05Z',
}

describe('App', () => {
  afterEach(cleanup)

  beforeEach(() => {
    vi.clearAllMocks()
    api.get.mockImplementation(async (path) => ({
      data: path.endsWith('/document-1')
        ? {
            document: completedDocument,
            originalUrl: 'https://example.com/original',
            processedUrl: 'https://example.com/processed',
            thumbnailUrl: null,
          }
        : [completedDocument],
    }))
  })

  it('loads documents and opens detail with download links', async () => {
    const user = userEvent.setup()
    render(<App />)

    expect(await screen.findByText('invoice.pdf')).toBeInTheDocument()
    expect(screen.getByText('COMPLETED')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'View' }))

    expect(await screen.findByRole('dialog')).toHaveTextContent('Extracted metadata')
    expect(screen.getByRole('link', { name: 'Download processed' }))
      .toHaveAttribute('href', 'https://example.com/processed')
  })

  it('requests a presigned URL and uploads the selected file directly', async () => {
    api.post.mockResolvedValue({
      data: {
        documentId: 'new-document',
        uploadUrl: 'https://s3.example.com/signed',
      },
    })
    uploadToPresignedUrl.mockResolvedValue()
    const user = userEvent.setup()
    render(<App />)
    const file = new File(['pdf-data'], 'contract.pdf', { type: 'application/pdf' })

    await screen.findByText('invoice.pdf')
    await user.upload(screen.getByLabelText('Choose document'), file)
    await user.click(screen.getByRole('button', { name: /upload for processing/i }))

    await waitFor(() => expect(api.post).toHaveBeenCalledWith('/v1/documents/upload-url', {
      fileName: 'contract.pdf',
      contentType: 'application/pdf',
      sizeBytes: file.size,
    }))
    await waitFor(() => expect(uploadToPresignedUrl).toHaveBeenCalledWith(
      'https://s3.example.com/signed',
      file,
      expect.any(Function),
    ))
  })

  it('rejects unsupported files before calling the API', async () => {
    render(<App />)
    await screen.findByText('invoice.pdf')
    const file = new File(['zip'], 'archive.zip', { type: 'application/zip' })

    fireEvent.change(screen.getByLabelText('Choose document'), {
      target: { files: [file] },
    })

    expect(screen.getByText('Only PNG, JPEG, and PDF files are supported.')).toBeInTheDocument()
    expect(api.post).not.toHaveBeenCalled()
  })
})
