import { api } from './client'
import type { StoredFile } from './types'

export async function listFiles(): Promise<StoredFile[]> {
  const { data } = await api.get<StoredFile[]>('/files')
  return data
}
