# Nytherix Mystery

## Version 0.8.0 (development build)
- Minecraft Java 1.21.11, Fabric Loader 0.18.4, Java 21.
- Lobby and arena coordinates are saved immediately and restored when the server starts.
- Queue countdown starts when at least two players are queued; it cancels if the queue drops below the minimum.
- Roles are assigned at round start: Killer, Detective, and Innocent.
- Killer receives a stone sword; Detective receives a bow and arrows; Innocents receive a compass.
- Six named vanilla villager NPCs chase eligible runners and tag them by proximity.
- Tagged players are moved to spectator mode until the round ends; their prior game mode is restored.
- The round ends when the killer is eliminated, all runners are tagged/eliminated, or the timer expires.
- Admin commands: `/nm status`, `/nm lobby set`, `/nm lobby join`, `/nm arena set`, `/nm queue join`, `/nm queue leave`, `/nm role`, `/nm start`, `/nm stop`.

## Current limitations
This is still an early playable prototype, not a finished Murder Mystery 2 recreation. NPCs are vanilla villagers with names, not real player-model bots or custom skins. Advanced bot tactics, map voting, multiple finished maps, economy/shop, cosmetic skins, and full mobile-control testing are not implemented yet. A successful build confirms compilation only; in-game multiplayer behavior still needs testing.

## Build
Requires JDK 21. Run `gradle build`; the mod JAR is generated in `build/libs/`. GitHub Actions builds the project and uploads the JAR artifact.
