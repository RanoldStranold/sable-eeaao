# Sable: Everything Everywhere All at Once

A Sable addon that keeps every sub-level loaded, always — your airships, cars, and
everything else keep running whether a player is nearby or not. Sub-levels that were
already frozen get woken up too, including ones in parts of the world nobody has visited.

Toggle it any time, no restart needed:

```
/gamerule forceloadAllSublevels true/false
```

Default is `true`. Setting it to `false` puts everything back to sleep.

> ⚠️ **This costs performance, by design.** Every loaded sub-level is physics-simulated
> every tick. Keep your sub-level count sensible.

Requires [Sable](https://modrinth.com/mod/sable). Minecraft 1.21.1, NeoForge.
