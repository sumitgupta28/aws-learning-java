import { BFF_URL } from '../config'

const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE'])

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

interface ErrorBody {
  message?: string
}

export async function apiFetch<T>(
  path: string,
  init: RequestInit = {},
): Promise<T> {
  const method = (init.method ?? 'GET').toUpperCase()
  const headers = new Headers(init.headers)

  headers.set('Accept', 'application/json')
  if (init.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  if (MUTATING_METHODS.has(method)) {
    const csrfToken = readCookie('XSRF-TOKEN')
    if (csrfToken) {
      headers.set('X-XSRF-TOKEN', csrfToken)
    }
  }

  const response = await fetch(`${BFF_URL}${path}`, {
    ...init,
    method,
    headers,
    credentials: 'include',
  })

  if (response.status === 401) {
    window.dispatchEvent(new Event('auth:required'))
  }

  if (!response.ok) {
    const body = (await readJson(response)) as ErrorBody | null
    throw new ApiError(response.status, body?.message ?? requestFailure(method, path))
  }

  if (response.status === 204) {
    return undefined as T
  }

  return (await response.json()) as T
}

function readCookie(name: string): string | null {
  const encodedCookie = document.cookie
    .split('; ')
    .find((cookie) => cookie.startsWith(`${name}=`))
    ?.slice(name.length + 1)

  return encodedCookie ? decodeURIComponent(encodedCookie) : null
}

async function readJson(response: Response): Promise<unknown> {
  try {
    return await response.json()
  } catch {
    return null
  }
}

function requestFailure(method: string, path: string): string {
  return `${method} ${path} failed`
}
