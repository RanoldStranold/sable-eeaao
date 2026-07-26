# Sable: Everything Everywhere All at Once (Aeronautics Addon)

Force-loads every Sable sub-level, everywhere, all at once. Ships, planes and balloons keep
simulating whether or not a player is nearby.

> ### ⚠️ This mod is deliberately unbounded
> Every loaded sub-level is physics-simulated every tick. On a world with many ships this
> will cost a great deal of server performance. That is the entire point of the mod — but
> know what you are installing.

## Requirements

- Minecraft 1.21.1, NeoForge 21.1.x
- [Sable](https://modrinth.com/mod/sable) (required)

SSRD is **not** required. This mod pairs naturally with it — SSRD lets you *see* distant
sub-levels, this one keeps them *running* — but it works on any Sable setup.

## Usage

Install it. Every sub-level gets a permanent force-loading ticket as it enters the world.

Toggle at runtime, no restart required:

```
/gamerule eeaaoLoadEverything false
```

Turning it off immediately releases every ticket this mod added. Tickets added by hand with
`/sable forceload` or by SSRD use different ticket types and are never touched.

## How it works

Sable exposes a `SubLevelObserver` hook that fires when a sub-level is added to a level's
container. The mod attaches one observer per level and calls `addForceLoadTicket` with its
own ticket type, keyed by `Unit` so there is exactly one EEAAO ticket per sub-level.

Two useful properties of Sable's ticket system make this cheap:

- **Tickets are idempotent.** One ticket per type+key per sub-level; re-adding is a no-op.
- **Tickets are persisted** in the world's saved data, so they survive restarts.

That means there is no polling and no per-tick cost — the mod does work only when a
sub-level appears or the gamerule changes. It also uses **no mixins**, only Sable's public
API, which makes it considerably more robust across Sable updates than most addons.

## Known limitation: never-visited sub-levels

Sable only exposes **loaded** sub-levels — `getAllSubLevels()` and the `@e` selector both
return live `ServerSubLevel` objects. Unloaded sub-levels live in the *holding chunk map*,
serialized under `<world>/sublevels/` and anchored to a "holding chunk"; Sable only notices
them once that anchor chunk is itself loaded.

So the current behaviour is a ratchet: any sub-level that loads once (because a player went
near it) is ticketed and never unloads again. Coverage grows over time but a ship in chunks
nobody has ever visited stays asleep.

Closing that gap needs one of:

1. **Vanilla-forceload the anchor chunks** (`ServerLevel.setChunkForced`), letting Sable's
   own `processChanges()` pick the sub-levels up through its normal pipeline. Cleanest, but
   requires enumerating anchor chunks from the `sublevels/` storage.
2. **Call `SubLevelHoldingChunkMap.loadHoldingSubLevel(...)` directly.** It does exactly what
   is needed, but is marked `@ApiStatus.Internal` — reflection or a mixin, and liable to
   break across Sable versions.

Option 1 is preferred; it keeps the mod mixin-free.

## Building

`libs/sable-neoforge-*.jar` is gitignored (not ours to redistribute). Drop the Sable jar
matching your target version into `libs/` before building:

```bash
./gradlew build
```

Output lands in `build/libs/`.

## License

All Rights Reserved. See [LICENSE](LICENSE) for details.
