export type ShardMode = 'NORMAL' | 'DUAL_WRITE'
export type MigrationStatus = 'IDLE' | 'RUNNING' | 'COMPLETED' | 'FAILED'
export type PipelineStep = 'prepare' | 'migrate' | 'cutover' | 'cleanup'

export interface Topology {
  version: number
  mode: ShardMode
  primaryShards: string[]
  targetShards: string[]
}

export interface ShardStatus {
  shardId: string
  status: 'PRIMARY' | 'TARGET / DUAL-WRITE' | 'STANDBY'
  rowCount: number
  sharePercentage: number
  sampleUserIds: string[]
}

export interface MigrationProgress {
  rowsTotal: number
  rowsScanned: number
  rowsMoved: number
  status: MigrationStatus
  error: string | null
  startedAt: string | null
  finishedAt: string | null
}

export interface RoutingEvent {
  timestamp: string
  action: 'READ' | 'WRITE' | 'DUAL-WRITE' | 'CUTOVER' | string
  userId: string | null
  shardId: string | null
  hashValue: string | null
  detail: string
}

export interface ClusterStatus {
  topology: Topology
  shards: ShardStatus[]
  migration: MigrationProgress
  routingEvents: RoutingEvent[]
}

export interface ProfileRequest {
  userId: string
  username: string
  email: string
}

export interface ProfileResponse extends ProfileRequest {
  servedByShard: string
  hashValue: string
  latencyMs: number
}

export interface MigrationResponse {
  rowsTotal: number
  rowsScanned: number
  rowsMoved: number
  status: MigrationStatus
  error: string | null
  startedAt: string | null
  finishedAt: string | null
}

export type ScaleAction = { kind: 'add'; shardId: 'pg-shard-4' } | { kind: 'remove'; shardId: 'pg-shard-3' }
