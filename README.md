# MinePolis Economy

A modular economy ecosystem for MinePolis.

## Modules

- `server` — Paper 1.21.1 server plugin. Owns all authoritative game and economy data.
- `client` — NeoForge 1.21.1 client mod. Provides the client UI and cosmetic rendering.
- `common` — shared protocol and data contracts. Contains no platform-specific code.

## Requirements

- Java 21
- Gradle 8.10.2 (CI installs this automatically)
- Paper 1.21.1
- NeoForge 21.1.x
- MySQL 8.0+ (planned; database integration will be added in a later step)

## Build

```bash
gradle build
```

Artifacts are generated under each module's `build/libs` directory.

## Current status

The initial project skeleton is being established. Economy, database, networking, contracts, banking, property income, cosmetics and metro features will be implemented incrementally.

## Architecture rule

The server is authoritative. The client must never decide balances, prices, rewards, permissions or transaction outcomes.
