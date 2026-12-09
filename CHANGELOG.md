# BlockParty 2.1.3

- Fixed BlockParty Live website music starting late: the selected track is now preloaded during the five-second teleport countdown and starts at the shared match-start timestamp.
- The Worker timeline and Minecraft clients receive the same scheduled start instant; the server-side music duration clock remains at zero until that instant.
- Preserved pause/resume at floor collapse so music continues from the exact paused position.
- Applied the same shared-start scheduling to track loops and the special Dåseduft count-in.
- Includes the live server telemetry integration from the 2.1.1 development branch.

# BlockParty 1.6.21

- Reduced special-event frequency from every 3–4 rounds to every 6–7 rounds, targeting approximately four special events in a 25-round match. Blizzard's possible second consecutive round is accounted for, keeping the total around four to five special rounds.

# BlockParty 1.6.20

- Reworked the lobby stats sidebar: renamed the heading to “Dine BP Stats”, translated the four labels to Norwegian and compacted the aligned value column to one space after the longest label.
- Removed the “Spillet begynner om 5 sekunder” chat announcement while keeping the pre-match title countdown.
- Removed the “Speed Increased! … second rounds.” chat announcement.
- Added a personal “＋1 poeng” notification whenever a player survives a round.
- Reworked PowerUp pickup announcements: the player name uses their rank colour, “plukket opp en” is grey, and the actual PowerUp name is bold aqua.
- Refined the Now Playing chat layout with a 35-space bottom divider and title/artist alignment centred beneath the heading.

# BlockParty 1.5.47

- Reworked lobby hotbar controls: unregistered visitors receive only the Join Game Nether Star in hotbar slot 5, with that slot automatically selected when entering via `/bp`.
- Right-clicking the Nether Star enrolls the player, removes the star and replaces it with a Magma Cream in slot 1 (`Stem på en sang!`) and a Slime Ball in slot 9 (`Forlat BlockParty`).
- Updated lobby item matching and protection for the new item types and labels. Returning players are reset to the single Nether Star until they enroll again.

## 1.5.43
- Added nine individually timecoded vocal lighting accents to Dåseduft i luften (one hit per word).
- Reduced chorus movement intensity and beam width for a calmer, more realistic concert look.
- Added beat-synchronised pan/tilt movement to Tracking Spotlights, with independent smooth motion per fixture.
- Advanced the lighting playback clock by 600 ms to compensate for observed audio/output latency; verify and tune in-game.

# BlockParty 1.5.42

- Added a hand-authored lighting structure for “Dåseduft i luften” using the existing per-track music show director.
- The song now transitions through its intro, verses, pre-choruses, choruses, saxophone solos and outro with section-specific palettes, brightness, movement, beam spread and Spark Fountain patterns.
- The song's spoken count-in remains excluded from the generic five-second pre-match lighting cue.
- Preserved the 1.5.41 music-show architecture and all other newer changes.

# BlockParty 1.5.38

- Added admin-only `/bp debug <id>` for a complete no-player rehearsal controlled from the lobby.
- Debug Mode uses the normal lobby music vote to select the track, then runs the regular match countdown, round transitions, dance-floor changes, music playback and StageBox lighting without teleporting a real player onto the floor.
- The virtual test survivor keeps the match running through the full round limit; debug matches do not award wins, points, MVPs or player statistics. `/bp stop <id>` stops a rehearsal safely.

# BlockParty 1.5.37

- Added a hand-mapped song structure for "Det Går Likar No", covering the two-part intro, verses, pre-choruses, choruses, pre-verse, interlude, solo and outro using the supplied timestamps.
- The manually mapped sections now drive the song's lighting energy envelope, including gradual builds through pre-choruses, stronger choruses, a moderately energetic solo and a fade-down outro.
- Other songs continue using their measured audio-energy profiles until their structures are manually reviewed.

# BlockParty 1.5.36

- Added per-track StageBox lighting direction for all 23 tracks in the main playlist, using measured audio-energy envelopes from the bundled OGG files.
- Added six stable song-specific colour and movement identities, with smooth energy interpolation driving fixture brightness, movement speed, colour changes and Spark Fountain intensity.
- Kept BPM/beat-offset synchronization and the elapsed music playback clock as the timing source. The energy profiles describe dynamics, not verified verse/chorus boundaries; manual section markers can be added after listening reviews.

# BlockParty 1.4.25

- Fixed song-vote attempt counters persisting between matches. All players receive a fresh three-selection allowance at match start and counters are cleared again when the match ends.
- Lobby join announcements now identify the destination: `PLAYER ble med i BlockParty XMAS-lobbyen. Bli med du også! /bp` or `PLAYER ble med i BlockParty CLASSIC-lobbyen. Bli med du også! /bp`. Announcements are broadcast server-wide and only on first entry to that lobby session.

# BlockParty 1.4.24

- Changed the song-vote limit notice from light pink to light red (`ChatFormatting.RED`).
- Added the negative `COTTON PICKER` power-up. For the player who collects it, every dancefloor block is shown as white wool using individual client-only block updates; the server world and other players' views are unchanged.
- Restores the player's real floor view at the end of the round and when leaving the arena.

# BlockParty 1.4.23

- Prevented song-vote chat spam: each successful song selection is announced only once; repeated clicks on the current song do not broadcast or consume a change.
- Limited each player to three distinct song selections per voting session (initial vote plus two changes). After the third selection, a light-red message says `Du kan ikke stemme flere ganger.. :-)` and further changes are blocked.
- Reset vote-change counters when players leave the arena/BlockParty area and when a match ends.

# BlockParty 1.4.22

- After a player successfully votes for a song, immediately open the separate Classic / Memory Mode GUI so the mode vote cannot be overlooked.
- Keep mode voting available during the automatic 10-second countdown, allowing players to choose after the second song vote has started the countdown.
- Preserve the existing song vote when the mode GUI opens; Classic remains the default if nobody votes for a mode.

# BlockParty 1.4.21

- Changed `/bp` into a map-selection chest GUI with exactly two choices: dark-green concrete for Classic/Main and red concrete for Xmas.
- Selecting a map saves/restores the player's normal inventory through the existing arena session flow, then teleports them to the selected lobby and supplies the standard BlockParty lobby items.
- Added `/bp main` as a direct lobby command; retained `/bp xmas` and `/bp join <id>`.

# BlockParty 1.4.8

- Fixed the Xmas arena screen creating a new Text Display every refresh. Existing tagged displays are now reused and updated in place, while misplaced and duplicate displays are removed. This prevents unbounded entity buildup and the resulting client/server performance degradation.

# BlockParty 1.4.7

- Fixed the Xmas arena screen entity lookup so persisted displays are found across the full world height instead of being respawned every 20 ticks.
- Retained the separate eight-track Xmas playlist and its own voting catalogue.

# BlockParty 0.5.0-alpha

- Classic Mode remains the only available game mode; Hardcore Mode is intentionally deferred.
- Added the Leap power-up: an immediate high jump to help players reposition during a round.
- Added the Color Teleporter power-up: teleports the player to an unoccupied, safe tile in the currently announced target color.
- Power-up waves are now a bonus rather than a guaranteed event every round: 35% spawn chance, at least one full round between successful waves, up to five beacons, and wider spacing between them.
- Reduced arena floor limits: `/bp generate <id>` now creates a 40x40 floor by default; allowed sizes are 24x24 through 50x50.
- The game now snapshots the complete main inventory, armor, offhand and selected hotbar slot before a match, clears the inventory for play, and restores the snapshot when the player leaves, is eliminated from the match, or the match ends. A normal disconnect is handled by the logout event. Abrupt process crashes are not yet covered by a disk-persisted inventory journal.
- Retained the existing lobby music voting / DJ playlist, player profiles, ranks, leaderboard and 15-round match structure.

This is a source update. Use GitHub Actions to compile before installing the JAR. A full NeoForge Gradle compile has not been run in this environment.
