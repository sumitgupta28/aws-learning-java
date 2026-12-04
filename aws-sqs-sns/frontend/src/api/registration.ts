import axios from 'axios'

export interface RegisterUserRequest {
  fullName: string
  email: string
  password: string
}

export interface RegisterUserResponse {
  userId: string
  email: string
  status: 'PENDING_VERIFICATION' | 'ACTIVE'
}

/** RFC 7807 body returned by registration-service. */
interface ProblemDetail {
  title?: string
  detail?: string
  errors?: Record<string, string>
}

export class RegistrationError extends Error {
  readonly status?: number
  readonly fieldErrors: Record<string, string>

  constructor(message: string, status?: number, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'RegistrationError'
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '',
  timeout: 15_000,
})

export async function registerUser(request: RegisterUserRequest): Promise<RegisterUserResponse> {
  try {
    const { data } = await api.post<RegisterUserResponse>('/api/v1/users/register', request)
    return data
  } catch (error) {
    throw toRegistrationError(error)
  }
}

export function toRegistrationError(error: unknown): RegistrationError {
  if (!axios.isAxiosError(error)) {
    return new RegistrationError('Something went wrong. Please try again.')
  }
  const status = error.response?.status
  const problem = (error.response?.data ?? {}) as ProblemDetail
  if (status === undefined) {
    return new RegistrationError('Cannot reach the registration service. Check your connection and try again.')
  }
  if (status === 409) {
    return new RegistrationError('An account with this email already exists. Try signing in instead.', status)
  }
  if (status === 400) {
    return new RegistrationError(problem.detail ?? 'Please fix the highlighted fields.', status, problem.errors ?? {})
  }
  return new RegistrationError(
    problem.detail ?? `Registration failed (HTTP ${status}). Please try again later.`,
    status,
  )
}
