export interface AuthResponse {
  accessToken: string
  tokenType: string
  expiresInSeconds: number
}

export interface Credentials {
  email: string
  password: string
  regionCode: string
}

export interface UserProfile {
  id: string
  email: string
  regionCode: string
  createdAt: string
}

export interface ProblemDetail {
  title?: string
  detail?: string
  status?: number
  errors?: Record<string, string> | Array<{ field?: string; message?: string }>
}
