# Shard migration feature

`ShardMigrationService` runs online scale-out and scale-in migrations in four guarded phases:

```mermaid
flowchart LR
  Prepare[Enable dual-write] --> Backfill[Copy to target owner]
  Backfill --> Cutover[Promote target ring]
  Cutover --> Cleanup[Delete non-owner copies]
```

Writes continue to the old primary and new target owners during backfill. The service only allows cutover after a
successful backfill, and cleanup only after cutover. Progress is kept in memory and exposed through cluster status.
