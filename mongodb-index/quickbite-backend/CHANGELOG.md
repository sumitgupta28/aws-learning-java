# Changelog

## Unreleased
- Pin the Gradle daemon to Java 21 to keep builds compatible with newer system JDKs.
- Add users, restaurants, orders and loginCodes collections with unique, 2dsphere, multikey, ESR compound and TTL indexes.
- Add database seeder and `/api/debug/indexes` index inspector.
