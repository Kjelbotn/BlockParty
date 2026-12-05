# BlockParty 2.0.32

A NeoForge mod for **Minecraft 1.21.1** (Java 21), inspired by the classic BlockParty minigame.

> **Current development version:** 2.0.32  
> **Minecraft:** 1.21.1  
> **Mod loader:** NeoForge 21.1.x  
> **Java:** 21

BlockParty includes Classic, Memory and Hardcore game modes, generated arenas, music voting and playback, progression systems, power-ups, special round events, and optional StageBox lighting integration.

## Game modes

- **Classic:** Find and stand on the announced floor colour before the other colours disappear.
- **Memory:** Memorize the revealed floor pattern, then find the required colour after the floor is obscured.
- **Hardcore:** A more demanding mode with normal target-colour assistance hidden.

Matches support 2–10 players and up to 25 rounds. Solo and debug tools are available to administrators for testing.

## Getting started

1. Install the matching NeoForge version for Minecraft 1.21.1.
2. Put the BlockParty JAR in the server's `mods` folder. Clients joining the server also need the mod.
3. Start the server and configure or generate an arena.
4. Join an arena using the lobby's Join Game item or a command.

Useful player commands:

- `/bp` — open the map selection menu.
- `/bp join <id>` — join an arena by ID.
- `/bp leave` — leave the lobby or match.
- `/bp leaderboard` — view the leaderboard.
- `/bp rank` — view your rank.

The available arenas depend on the IDs configured on the server. Common arena IDs include `main` and `xmas`.

## Match features

- Automatic lobby countdown when enough players have joined.
- Classic, Memory and Hardcore modes.
- Up to 25 rounds, with the round timer decreasing as the match progresses.
- Automatic player elimination and spectator handling.
- Solo mode and debug mode for controlled testing.
- Classic and Christmas arena variants.
- Round events, including Color Chaos, Blackout, Rainbow Rush, Slippery Floor, Invisible Colors, Color Hunt, Blizzard, Color Infection and TNT Rain.
- A dynamic HUD and scoreboard showing relevant match information.

## Power-ups

The current power-up set includes:

- Speed Upgrade
- Night Vision
- Super Jump
- Slowness
- Leap
- Color Teleporter
- Color Scanner
- Lucky Landing
- Color Rain
- Cotton Picker
- Blackout
- Fake Color
- Pumpkin Vision
- Panic Mode
- Full Som Faen
- Freeze
- TNT

Power-ups are spawned through the in-game beacon system and their effects are managed by the match.

## Music and voting

BlockParty has separate main and Christmas playlists.

- Players can vote for tracks in the lobby.
- The lobby BP Stats sidebar uses colon-free labels and a shared right-aligned value edge.
- Players can change their vote, and the menu displays voting information.
- Random Song is available.
- The game handles playback, looping and match-related pause/resume.
- Main-playlist tracks have BPM/beat timing data and music-show energy profiles.
- Optional StageBox integration can synchronize stage lights, tracking spotlights and spark fountains with the music.

BlockParty controls its own music timing; StageBox speaker playback is not used as the match music source.

## Progression

- Persistent points and a 15-rank progression system.
- Wins, games played, personal bests, win streaks, MVP awards and podium finishes.
- Player profiles, rank lists and leaderboards.
- Achievements and daily challenges.

## Arenas and Christmas content

The mod includes arena generation and tools for configuring arena areas, lobby areas, spectator areas, displays and podiums. The Christmas arena has its own playlist and visual effects.

**Important:** Arena generation can modify or clear blocks around the build location. Always use a suitable empty area and back up the world before generating or demolishing an arena.

## Administrator commands

Administrator commands include arena management, generation, configuration, match control, debug tools, statistics management and music reload.

Examples:

- `/bp help`
- `/bp generate <id>`
- `/bp join <id>`
- `/bp start <id>`
- `/bp forcestart <id>`
- `/bp stop <id>`
- `/bp demolish <name>`
- `/bp music reload`

Some commands require operator permissions. Use `/bp help` in-game for the current command list and syntax.

## StageBox integration

StageBox integration is optional. When StageBox is installed and available, BlockParty can control supported stage fixtures and synchronize lighting effects with the current song and match phase. Missing or incompatible StageBox components should not be required for the core BlockParty game to run.

## Building from source

Requirements:

- JDK 21
- Gradle 8.10.2 (the GitHub Actions workflow configures this)
- NeoForge development environment for Minecraft 1.21.1

The active Gradle project is located in:

`BlockParty-NeoForge-1.21.1/`

Build locally from that directory:

```bash
gradle build
```

The JAR is produced in `build/libs/`.

GitHub Actions builds the project on pushes and pull requests to `main`, verifies playlist audio and checks that required music and arena resources are included in the resulting JAR.

## Versioning and updates

The version displayed at the top of this README must match `mod_version` in `BlockParty-NeoForge-1.21.1/gradle.properties`.

**When publishing an update, update both places in the same commit:**
1. Change `mod_version` in `gradle.properties`.
2. Change the version in this README heading and current development version line.
3. Add a short entry to the release notes or GitHub release describing the changes.
4. Confirm that the GitHub Actions build succeeds before distributing the JAR.

The main branch is the canonical development branch. Feature work should be merged into `main`; the root-level legacy source tree is not the active Gradle project.

## Reporting issues

When reporting a bug, include the BlockParty version, Minecraft and NeoForge versions, relevant server/client log excerpts, and steps to reproduce the issue.
