# Nytherix Mystery

## Version 0.7.1
- Lobby and arena positions are saved in the world save folder and restored when the server starts.
- `/nm lobby set` and `/nm arena set` write the saved locations immediately, without waiting for server shutdown.
- Built for Minecraft Java 1.21.11 with Fabric and Java 21.


Christmas-season mystery / tag minigame mod for Minecraft Java 1.21.11 + Fabric.

## Prototype 0.3.0
- `/nm start` starts a three-minute round and spawns six named wandering NPC taggers.
- NPCs use vanilla path navigation to move toward nearby players; touching distance tags a player without damage or weapons.
- `/nm status` shows round time and number of tagged players.
- `/nm stop` ends the round.
- NPCs currently have ordinary villager models and distinct names, not custom player skins or Christmas costumes.
- Christmas decorations are reserved for future maps and lobby areas only.

## Current limits
This is an early tag-mode prototype, not a complete MM2 recreation. NPCs use vanilla villager models and AI navigation. They do not yet have custom player skins, learned strategies, hiding behavior, player roles, map voting, a shop, or finished Christmas maps. The current gameplay is non-weapon tag: bots tag runners by proximity.

## Build
Requires JDK 21 and Gradle 8.14. Run `gradle build`; the JAR is generated in `build/libs/`. GitHub Actions builds on pushes and pull requests and uploads the JAR as an artifact.

## Commands
- `/nm start`
- `/nm status`
- `/nm stop`
