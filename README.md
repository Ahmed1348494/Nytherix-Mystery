# Nytherix Mystery

Christmas-season social mystery / tag minigame mod for Minecraft Java 1.21.11 + Fabric.

## Prototype 0.2.0
- `/nm start` starts a three-minute round and spawns six named wandering NPCs.
- `/nm status` displays round state and remaining time.
- `/nm stop` ends the round.
- NPCs use ordinary Minecraft villager appearances and names, not Christmas costumes.
- Christmas decorations belong to future maps and lobby areas only.

## Current limits
This is an early prototype, not a complete MM2 recreation. NPCs currently use vanilla villager wandering AI. They do not yet have custom player skins, chase/hide/learning behaviors, role-specific logic, or tag detection. Map voting, a shop, and custom Christmas maps are not implemented yet.

## Build
Requires JDK 21 and Gradle 8.14. Run `gradle build`; the JAR is generated in `build/libs/`. GitHub Actions builds on pushes and pull requests and uploads the JAR as an artifact.

## Commands
- `/nm start`
- `/nm status`
- `/nm stop`
