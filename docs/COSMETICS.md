# MinePolis Cosmetics

## Current implementation

The cosmetics system is split between the Paper server and the NeoForge 1.21.1 client.

- The shared catalog contains 70 accessory IDs and server-authoritative prices.
- A player has exactly one equipped cosmetic slot.
- Ownership and loadout are persisted in MySQL.
- Cosmetic purchases debit the wallet and grant ownership in one SQL transaction.
- Paper validates every purchase and equip request. The client never supplies a price.
- Equipped state is synchronized only when a player joins, equips, or unequips; there are no per-tick cosmetic packets.

## Controls

- `K`: open the cosmetics shop.
- `M` -> `Магазин аксессуаров` or `Моя коллекция`: open the same shop.
- `O`: hide/show other players' cosmetic renderings locally.

## Performance limits

- Cosmetic visuals are client-rendered. Paper does not spawn pet entities.
- No per-player repeating scheduler tasks are created.
- Rendering is skipped beyond 64 blocks.
- At most 24 cosmetic models are drawn in one rendered frame.
- The current renderer draws one lightweight item model per accessory.
- The client can disable all other players' cosmetics with `O`.
- Cosmetic state is synchronized on state changes, not every tick.

These limits bound the rendering work but do not replace testing on the target server and a range of client hardware.

## 3D preview status

The shop renders an animated 3D preview using distinct built-in Minecraft item models as temporary proxies for catalog entries. These are placeholders, not final custom accessory meshes. Dedicated wing geometry, cloth motion, custom pet models, and per-accessory animation rigs are still a separate asset/renderer pass.

## MySQL tables

- `minepolis_cosmetics_owned`: purchased accessory IDs.
- `minepolis_cosmetics_loadout`: one nullable equipped accessory ID per player.

Both tables are created automatically during plugin database initialization.

## Distribution

Install the Paper plugin JAR on the server and the NeoForge client mod JAR on every player client. Both sides must use the matching build from this project.
