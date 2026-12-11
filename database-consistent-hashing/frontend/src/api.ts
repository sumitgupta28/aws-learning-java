import axios from 'axios'
import type { ClusterStatus, MigrationResponse, ProfileRequest, ProfileResponse, ScaleAction } from './types'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_URL ?? 'http://localhost:8080',
  timeout: 30_000,
})

export function getErrorMessage(error: unknown): string {
  if (axios.isAxiosError<{ detail?: string }>(error)) {
    return error.response?.data?.detail ?? error.message
  }
  return error instanceof Error ? error.message : 'Unexpected request error'
}

export async function fetchClusterStatus(signal?: AbortSignal): Promise<ClusterStatus> {
  const { data } = await http.get<ClusterStatus>('/api/admin/cluster-status', { signal })
  return data
}

export async function saveProfile(profile: ProfileRequest): Promise<ProfileResponse> {
  const { data } = await http.post<ProfileResponse>('/api/users', profile)
  return data
}

export async function fetchProfile(userId: string): Promise<ProfileResponse> {
  const { data } = await http.get<ProfileResponse>(`/api/users/${encodeURIComponent(userId)}`)
  return data
}

export async function seedUsers(count: number): Promise<number> {
  const { data } = await http.post<{ processed: number }>('/api/users/seed', null, { params: { count } })
  return data.processed
}

export async function prepareMigration(action: ScaleAction): Promise<void> {
  if (action.kind === 'add') {
    await http.post('/api/admin/shards/prepare-add', null, { params: { newShardId: action.shardId } })
  } else {
    await http.post('/api/admin/shards/prepare-remove', null, { params: { removeShardId: action.shardId } })
  }
}

export async function runMigration(): Promise<MigrationResponse> {
  const { data } = await http.post<MigrationResponse>('/api/admin/shards/migrate')
  return data
}

export async function cutover(): Promise<void> {
  await http.post('/api/admin/shards/cutover')
}

export async function cleanup(): Promise<number> {
  const { data } = await http.post<{ rowsDeleted: number }>('/api/admin/shards/cleanup')
  return data.rowsDeleted
}
