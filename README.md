# Nytherix Mystery

## Version 0.8.3 (development build)
- Minecraft Java 1.21.11, Fabric Loader 0.18.4, Java 21.
- Lobby and arena coordinates are saved immediately and restored when the server starts.
- Queue countdown starts when at least two players are queued; it cancels if the queue drops below the minimum.
- Roles are assigned at round start: Killer, Detective, and Innocent.
- Round eliminations use close-range tagging; player damage is disabled while a round is active.
- Six named vanilla villager NPCs choose the nearest eligible runner in their world, follow that target, and tag by proximity.
- Tagged players are moved to spectator mode until the round ends; their prior game mode is restored.
- Disconnecting players are immediately removed from the queue and active round state; win conditions are recalculated so a disconnected role cannot stall a round.
- If the server shuts down during a round, connected players' previous game modes are restored and round NPCs are cleaned up before locations are saved.
- The round ends when the killer is tagged, all runners are tagged, or the timer expires.
- Operator-only commands: `/nm lobby set`, `/nm arena set`, `/nm start`, `/nm stop`. Player commands: `/nm status`, `/nm lobby join`, `/nm queue join`, `/nm queue leave`, `/nm role`.

## Current limitations
This is still an early playable prototype, not a finished Murder Mystery 2 recreation. NPCs are vanilla villagers with names, not real player-model bots or custom skins. Advanced bot tactics beyond nearest-target pursuit, map voting, multiple finished maps, economy/shop, cosmetic skins, and full mobile-control testing are not implemented yet. A successful build confirms compilation only; in-game multiplayer behavior still needs testing.

## Build
Requires JDK 21. Run `gradle build`; the mod JAR is generated in `build/libs/`. GitHub Actions builds the project and uploads the JAR artifact.
