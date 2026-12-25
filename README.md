# Nytherix Mystery

Christmas-themed Murder Mystery inspired minigame mod for Minecraft Java 1.21.11 + Fabric.

## Design decisions
- Seasonal Christmas decoration belongs to the maps and lobby only.
- Bots look like ordinary Minecraft players, each with a distinct configurable skin/name.
- Round roles: Murderer, Sheriff, Innocent.
- Bots are planned to navigate, hide, pursue, evade, and adapt to repeated encounters.
- This repository is the source project; a compiled JAR is not provided until a build is run and tested.

## Development status
**0.1.0 — project foundation**

This first commit establishes the Fabric mod project and command entry points. Bot AI, player-like rendered NPCs, maps, items, and the full round loop are planned development work, not implemented features yet.

## Build
Requires JDK 21 and Gradle (or the included Gradle wrapper once added).

```sh
gradle build
```

The mod JAR will be in `build/libs/`.

## Commands
- `/nm status` — show current development mod status.
- `/nm start` and `/nm stop` — reserved for round control; currently report that the round engine is under development.

## Bot appearance plan
Bots will use normal player-style skins (not Christmas costumes). The future bot roster will support distinct names, skins, and behavior profiles.
