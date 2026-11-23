import axios from 'axios'

export const api = axios.create({ baseURL: '/api' })

/** Extracts a readable message from axios / ProblemDetail errors. */
export function errorMessage(err: unknown): string {
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as { detail?: string; title?: string } | undefined
    return data?.detail ?? data?.title ?? err.message
  }
  return err instanceof Error ? err.message : String(err)
}
