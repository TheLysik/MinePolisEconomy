# MinePolis Economy

A modular economy ecosystem for MinePolis.

## Modules

- `server` — Paper 1.21.1 plugin. Owns all authoritative economy data and operations.
- `client` — NeoForge 1.21.1 mod. Renders the economy GUI, opened with **M**.
- `common` — platform-independent protocol and data contracts shared by both modules.

## Requirements

- Java 21
- Gradle 8.10.2 (CI installs this automatically)
- Paper 1.21.1
- NeoForge 21.1.172 for Minecraft 1.21.1
- MySQL 8.0+

## Build

```bash
gradle test build
```

Artifacts are generated under each module's `build/libs` directory. GitHub Actions also publishes the server and client JAR files for successful builds.

## Current implementation

- MySQL account storage using `DECIMAL(19,4)`.
- Asynchronous account initialization and player account creation.
- Centered client economy window with navigation for the planned economy sections.
- Paper-to-NeoForge plugin-message protocol.
- The GUI requests the player's balance from Paper; the server reads it from the account service and sends the authoritative value back.
- Shared binary protocol validation and automated round-trip tests.

## Planned economy sections

- Balance and transfers
- Bank
- Player contracts
- Real estate
- Accessories shop and collection
- Live metro map
- Transaction history

## Architecture and security rules

- Paper is authoritative for balances, prices, rewards, permissions and transaction outcomes.
- The NeoForge client is presentation-only and cannot directly change account data.
- Database work must not block the Paper main thread.
- Client requests are validated on the server and identify the player through the authenticated connection, never through a client-supplied UUID.


## Ограниченные предложения

Ограниченные предложения используют существующий каталог косметики и таблицу владения аксессуарами. При покупке сервер в одной MySQL-транзакции списывает Арконы, резервирует экземпляр фиксированного тиража, записывает номер экземпляра и добавляет аксессуар в обычную коллекцию игрока. Повторная покупка и перепродажа не поддерживаются.

Административные команды (право `minepolis.economy.admin`, по умолчанию OP):

- `/mp offers create <cosmetic_id> <price> <supply>` — создать выпуск для существующего ID из `CosmeticCatalog`.
- `/mp offers list` — список выпусков и их остатки.
- `/mp offers disable <UUID>` — временно остановить продажи.
- `/mp offers enable <UUID>` — возобновить остановленный выпуск.
- `/mp offers archive <UUID>` — навсегда убрать выпуск из магазина.

Тираж нельзя увеличить; распроданный или архивированный выпуск нельзя открыть повторно. Все административные изменения фиксируются в `minepolis_restricted_offer_admin_log`.
