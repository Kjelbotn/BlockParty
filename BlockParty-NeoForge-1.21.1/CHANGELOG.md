# BlockParty 2.1.1

- Added a shared scheduled music start timestamp used by the Minecraft client and BlockParty Live Worker.
- Minecraft clients now wait for the shared start instant instead of starting the track immediately on receiving the PLAY packet.
- Worker state keeps playback position at 0 until the scheduled start time, allowing the website to preload the OGG before playback.
- Website player waits for the Worker start timestamp before calling play(), preventing late media loading from skipping the opening seconds while preserving live catch-up for visitors who arrive mid-track.

# BlockParty 2.1.04

- Reduced player-presence HTTP and network failure messages from WARN to DEBUG so a rejected heartbeat no longer spams the server console every 30 seconds. The integration remains active and can still be diagnosed with DEBUG logging.

# BlockParty 2.0.33

- Rebuilt the lobby BP Stats rows using exact-width invisible spacer glyphs from a dedicated mod font. Labels share one left edge and values share one right edge without expanding the sidebar with approximate whitespace.
- Uses verified Mojangles character advances for the labels and numeric values.

# BlockParty 2.0.32

- Fixed the Java compilation error in the BP Stats font-width switch (duplicate case labels).
- Corrected the fixed-column layout to include the explicit label-to-number gap and right-align every value at the same absolute edge.
- Song-voting announcements remain regular-weight lime green.


# BlockParty 2.0.31

- Reworked lobby BP Stats into two independent fixed columns: labels start at the same left position and values share one fixed right edge, independent of each other's text length.
- Updated the default-font advance table for the labels and numeric values used by the stats display.
- Song-voting announcements use regular-weight lime-green text; the selected song and artist are no longer bold.


# BlockParty 2.0.30

- Right-align lobby BP Stats values against one shared right edge calculated from the widest complete label/value row; labels remain colon-free.
- Removed the redundant private “Du er påmeldt BlockParty!” confirmation after registration.
- Changed the now-playing song title to normal weight (not bold).
- Completed achievements are sorted by completion timestamp, oldest first and newest last.


# BlockParty 2.0.29

- Improved the lobby BP Stats sidebar: removed colons from labels and right-aligned all values to one shared pixel edge using measured Minecraft font widths.
- Kept the lobby join announcement on two lines without a BlockParty prefix on either line. The invitation “Bli med du også! /bp” is on its own line.
- Kept the lobby welcome and Nether Star instruction on separate lines.
- Kept music vote announcements lime green, with the selected song and artist bold.


# BlockParty 2.0.27

- Split the lobby welcome message into two separate chat lines: “Velkommen til BlockParty!” followed by “Trykk på Nether Star for å bli med!”

# BlockParty 2.0.26

- Song vote announcement now uses one consistent lime-green color for the player name, message, song title, artist and exclamation mark. The selected song and artist remain bold.
- Preserved the multicolored BlockParty prefix.

# BlockParty 2.0.25

- Removed the redundant private “Du stemte på en sang!” chat message.
- Vote announcements now show the actual selected song title and artist; the song text is highlighted in green and bold. Random votes are announced as “en tilfeldig sang”.

# BlockParty 2.0.24

- Registered the missing `blockparty_music:music_varres_jul` SoundEvent. The Xmas playlist entry and OGG were already present, but the server skipped the track because its sound event was not registered.
- Kept Vårres jul exclusive to the Xmas playlist.

# BlockParty 2.0.23

- Added Hans Rotmo's "Vårres jul" to the independent Xmas playlist, including its bundled audio and voting/playback entry. The sound-event registration was missing and is corrected in 2.0.24.
- Incremented the mod version to 2.0.23.

# BlockParty 1.6.26

- Aligned all lobby BP Stats values to one shared pixel column without label-specific spacing overrides.
- Extended the Now Playing bottom divider from 47 to 48 strokes.
- Changed the MATCH FERDIG heading to 13 green strokes on each side.
- Extended the MATCH FERDIG bottom divider to 66 green strokes.

# BlockParty 1.6.25

- Redesigned the match-finished chat card to match the Now Playing visual style.
- Centered match statistics and winner line beneath a green MATCH FERDIG heading.
- Removed the separate player-name line and matched the bottom green divider to the heading width.

# BlockParty 1.6.24

- Adjusted lobby BP Stats spacing to move the Points value into alignment with the other red values.
- Extended the Now Playing bottom green divider by five strokes (42 to 47).
- Changed the match-finished result card from centered chat lines to the normal left chat edge.

# BlockParty 1.6.23

- Fixed lobby statistics so every red value starts in the same pixel column, using vanilla font-width measurements instead of rounded character padding.
- Fixed `/bp solo` spawn selection to allow non-colliding light blocks above concrete tiles; match startup now reports an unsafe arena instead of throwing an exception and crashing the server.

# BlockParty 1.6.22

- Reworked Blizzard into readable directional wind gusts lasting 2.5 seconds, followed by short lulls.
- Snow particles now visibly drift with the wind, with brief denser whiteout bursts that preserve target-colour and HUD visibility.
- Wind applies gradual, capped horizontal pressure instead of occasional random sideways jolts.

# BlockParty 1.6.19

- Refined lobby stats spacing: five spaces after the longest label, with calculated padding to align the red values at a shared right edge.
- Updated Now Playing to use 15 continuous green strikethrough spaces on each side of the heading, with a normal gap before and after “NÅ SPILLES”, plus 25 continuous green strokes below.

# BlockParty 1.6.18

- Reduced lobby stats sidebar width and tightened label-to-value spacing while keeping all red values right-aligned.
- Anchored the Now Playing announcement at the left edge of chat, centered song and artist within the divider width, and replaced broken dash glyphs with green strikethrough spaces for a continuous 20-stroke bottom line.

# BlockParty 1.6.17

- Improved GitHub Actions build performance: audio verification runs only when audio assets or playlist definitions change.
- Added per-file SHA-256 audio validation/normalization cache so unchanged tracks are reused and only new or modified audio is processed.
- Enabled Gradle build caching and parallel execution; builds continue without an automatic clean.

# BlockParty 1.6.16

- Renamed the lobby statistics sidebar title to “BP Stats”.
- Reworked lobby stat spacing so all red values share a fixed right edge.
- Rebuilt the Now Playing dividers with connected heavy horizontal glyphs: 15 strokes on the bottom and matching four-stroke side sections around the centered heading.

# BlockParty 1.6.15

- Corrected lobby statistics spacing so red values share a consistent right edge.
- Reworked the Now Playing announcement with shared centering and matching, compact single-line dividers.

# BlockParty 1.6.14

- Updated the lobby sidebar to “BlockParty Stats” in bold yellow; stat labels are aqua and values are red, with consistent right-aligned spacing.
- Restyled the match sidebar to match the supplied reference: Dancers Left red/bold, Game Info aqua/bold, Your Stats green/bold; supporting rows use gray/white text. Kept the existing multicolour BlockParty heading unchanged.
- Replaced the chat-based “BlockParty starter om 10 sekunder!” announcement with a bold yellow action-bar countdown above the hotbar.
- Redesigned the Now Playing chat announcement with centered green dividers, a bold white “NÅ SPILLES” heading, a bold aqua song title, and a regular gray artist line.
- Shortened song-vote announcements to “[player] stemte på [song]”, omitting the artist name.

# BlockParty 1.6.13

- Spaced out the three achievement category buttons on the root menu: completed (lime) at position 3, in progress (orange) at position 5, and not started (red) at position 7.

# BlockParty 1.6.12

- Adjusted the song-vote threshold: in a two-player lobby both players must vote; with three or more players, all but one must vote before the countdown starts.

# BlockParty 1.6.11

- Song-voting lore now lists the Minecraft names of everyone who voted for each song, for both Main/New and Xmas playlists; shows “Ingen” when there are no votes.
- The lobby countdown now starts after all but one active player have voted for a song (minimum 2 players still required): 2 players = 1 vote, 3 = 2, 4 = 3, 5 = 4, and so on.

# BlockParty 1.6.10

- Corrected the lower StageBox laser aim: fixtures at Y 234 now use the calculated upward angle toward the dancefloor centre instead of a fixed near-vertical tilt. Their live movement stays biased upward. Fixtures at Y 252 retain their existing downward aim toward the stage.

# BlockParty 1.6.9

- StageBox Stage Laser Lights at Y 234 now point upward toward the sky, with only subtle movement around the upward aim. Lasers at Y 252 continue tracking downward toward the dancefloor. The distinction applies during both the pre-match cue and live show.

# BlockParty 1.6.8

- Extended both Optimist white lighting flashes from 0.20 to 0.50 seconds by starting them 0.30 seconds earlier. Preserved the blackout timing and chorus/song transitions.

# BlockParty 1.6.7

- Registered the Jahn Teigen “Optimist” music SoundEvent so the track passes server playlist validation and appears in the song-voting menu.

# BlockParty 1.6.6

- Fixed lobby music screen column order so track 01 starts in the leftmost column, followed by later tracks in the next column.
- Reduced horizontal column spacing substantially to make the complete playlist more compact.

# BlockParty 1.6.5

- Redesigned the lobby music screen as one compact list containing every track available in the current arena.
- Limited the display to a maximum of seven blocks in height, using additional columns as needed.
- Preserved natural reading order: song 01 starts at the top of the leftmost column, continues downward, then proceeds to the next column.
- Each row shows the song number, title, and current vote count.

# BlockParty 1.6.4

- Closed song voting as soon as the lobby countdown starts.
- Removed the Magma Cream song-voting item when the countdown begins.
- Blocked opening the song-voting menu and submitting song votes after countdown start, including stale open menus.

# BlockParty 1.6.3

- Kept the title book alone on row 1 of the 9x5 achievement detail menu; achievement entries now start on row 2.
- Adjusted pagination to 33 achievement entries per page to fit the four remaining rows alongside navigation controls.
- Swapped the root category positions so Fullført appears left, Pågående center, and Ikke påbegynt right.

# BlockParty 1.6.2

- Centered the three achievement category concrete buttons directly below the book in the 9x3 root menu (row 2, slots 12–14). The book remains the only item on row 1.

# BlockParty 1.6.1

- Changed the achievements category selector to a compact 9x3 GUI.
- Kept the achievement book alone on row 1; placed the red, orange and lime concrete category buttons side by side on row 2.
- Preserved the 9x5 layout for achievement lists and their pagination.

# BlockParty 1.6.0

- Reworked the achievements GUI as a fixed 9x5 menu (45 slots), with up to 41 achievements displayed per page.
- Category selection, previous/next page navigation and returning to categories now update the existing menu in place instead of opening a replacement screen. This prevents the GUI from closing during pagination and avoids resetting the mouse position when navigating.

# Changelog

## 1.5.46
- Rework chorus lighting with four distinct, wider two-axis spotlight paths (sweeps, diagonals, orbit-like arcs and figure-eights) instead of small forward-facing movement.
- Increase chorus brightness and movement speed, and distribute native Stage Light movement modes and wide-beam spread across fixtures for a fuller, more energetic rig.


## 1.5.45
- Shift all nine Dåseduft i luften vocal-word lighting accents 200 ms later to better align with the sung words.
- Give chorus tracking spotlights more varied two-axis movement, combining wider left/right sweeps with slower secondary arcs and independent tilt motion.


## 1.5.44
- Restore reliable YAY playback after the next floor has been regenerated, using the direct per-player sound packet.
- Remove the premature duplicate YAY cue from round completion; the sound now plays once at the between-round floor reveal.

# BlockParty 1.5.41

- Re-measured the 23 main-playlist OGG tracks and replaced coarse integer BPM entries with fractional tempo estimates derived from full-track beat tracking and onset autocorrelation.
- Preserved existing beat offsets: transient analysis alone could not establish the musical downbeat phase reliably enough to replace the hand-tuned offsets safely.
- Added the three missing main-playlist fallback durations (Inni Hodet Ditt, 99 Luftballons and Pink Cloud), preventing the server-side music clock from falling back to 180 seconds for those tracks.

# BlockParty 1.5.40

- Improved beat timing precision: playlists now accept fractional BPM and preserve beat offsets at millisecond resolution instead of rounding to 50 ms server ticks.
- Prevented mid-section lighting jumps by keeping each fixture's movement mode and spread stable for the full verse/pre-chorus/chorus section. Movement speed now has a subtle continuous variation, and chorus movement is more energetic.
- Removed phrase-counter-driven movement reassignment that could make StageBox lamps snap to new positions in the middle of a verse or chorus.

# BlockParty 1.5.39

- Fixed per-song StageBox choreography: hand-authored section types now select distinct palettes, brightness/pulse strength, movement modes, speed, beam spread/size and Spark Fountain patterns/intensity.
- Applied the supplied Det Går Likar No timeline as explicit intro, verse, pre-chorus, chorus, pre-verse, interlude, solo and outro looks. Section changes follow the elapsed song playback clock and BPM beat pulse.
- Kept generic energy-envelope behaviour as the fallback for tracks without hand-authored section markers.

# Changelog

## 1.4.65
- Rainbow Rush now rapidly cycles through every available floor colour for 2 seconds, then locks the final colour for the round.

## 1.4.64
- Greatly accelerated Color Infection: it spreads every 4 ticks, infects from multiple tiles at once, and can convert up to 12 floor blocks per pulse.

## 1.4.63
- Reworked Color Hunt into a real memory challenge: three candidate colours appear briefly, the correct colour is marked, then the clue disappears and the target concrete is removed from the hotbar.

## 1.4.62
- Slippery Floor now preserves momentum like vanilla ice instead of slowing players down.
- Increased TNT Rain to three bombs every 0.4 seconds, shortened fuses, and expanded blast radius.
- Blizzard now creates a dense snowstorm and periodic sideways wind gusts that affect movement.
- Reworked Color Hunt instructions to clearly show the candidate colours and explicitly identify the safe colour.
- Color Infection is now guaranteed as the first special event on round 3 and can appear with fewer floor colours.

## 1.4.61
- Added BlockParty-only hotbar navigation through slots 1, 5 and 9; scrolling is locked to concrete slot 5 when no hotbar power-up is carried.
- LEAP BOOST is placed in slot 1, rounds automatically select concrete slot 5, and activating LEAP returns selection to concrete.
- Added a compact active-effect HUD with live remaining-time display during matches.
- Added distinct sound feedback when LEAP is activated and when timed Freeze/Pumpkin Vision effects expire.


## 1.4.60
- Fixed Slippery Floor to preserve horizontal momentum and updated its Norwegian subtitle.
- Color Chaos now displays its two safe concrete blocks in hotbar slots 4 and 6.
- Extended Blackout Round and the Blackout penalty to 10 seconds; round cleanup no longer cancels the effect early.
- Hardcore actionbar now shows only the countdown; the target remains on the arena display.
- Added Color Hunt, two-round Blizzard, spreading Color Infection, and TNT Rain. TNT Rain blasts are restricted to captured dance-floor concrete and never damage stadium construction.
- Removed betting completely: hub entry, /bp bet, menu, wagers, payouts and settlement.

## 1.4.59
- Added rotating Random Events to Classic and Hardcore matches: Color Chaos, Blackout Round, Rainbow Rush, Slippery Floor and Invisible Colors.
- Color Chaos makes either of two announced colours safe; both appear on the arena display, actionbar and target item.
- Blackout briefly darkens vision, Rainbow Rush changes the target twice, Slippery Floor adds momentum, and Invisible Colors masks the floor after a short reveal.
- Added five new Main floor patterns and five festive Xmas floor patterns to later-round pattern pools.
- Added Hardcore Mode voting: players receive no target concrete item and must follow the target on the arena screen/actionbar.
- Added spectator winner betting using rank points: 10-point stake and 20-point reward for a correct prediction. Admin-stopped matches refund wagers.
- Existing rank names, thresholds and power-ups remain unchanged.

## 1.4.58
- Replaced the Xmas dance-floor artwork with the supplied Christmas BlockParty pixel-art design. The repair command now restores this design.


## 1.4.57
- Added an admin-only `/bp xmas repair-floor` command to restore the original 40x40 Christmas BlockParty floor without regenerating or modifying the surrounding arena.


## 1.4.56
- Cosmetics have been removed from the release candidate pending a complete redesign and proper in-game implementation/testing.
- No cosmetic particle placeholders, cosmetic menu or cosmetic sound hooks are included in this build.


## 1.4.53
- Added a fixed Christmas-themed 40x40 concrete BlockParty logo floor to the Xmas arena, including candy-cane edging, snowflakes, holly, Santa hat and presents.
- The festive layout is captured as the arena's original floor and returns between rounds and after matches.


## 1.4.52
- Lucky Landing now intercepts every normal elimination path, including wrong-colour/floor-drop eliminations and leaving the playable floor; the rescue runs before power-up cleanup.


## 1.4.51
- Lucky Landing now activates only when the player has actually fallen below the arena's elimination height. It no longer intercepts normal round eliminations or other elimination paths.

## 1.4.50
- Lowered the YAY floor-return cue and removed it from match start.
- Preserve the captured original dance-floor layout for round 1; generated patterns begin in round 2.
- Judge safe standing by the player's full collision footprint, preventing edge-of-block false eliminations.
- Strengthened Lucky Landing fallback placement and restored its landing tile if the fall phase removed it.

## 1.4.49
- Convert the supplied YAY sound from Opus to Minecraft-compatible Vorbis during release builds.
- Trigger YAY only after the next floor has been repainted, and only for players still alive.

## 1.4.48
- Fixed the TNT penalty sound event reference so the mod compiles on NeoForge 1.21.1.

## 1.4.47
- Replaced the generic survivor cue with the bundled YAY.ogg for players still alive when the floor returns.
- Added TNT penalty power-up: launches the player high into the air with an explosion effect.

## 1.4.46
- Keep the player statistics sidebar visible only while physically inside a configured BlockParty lobby; hide it after leaving the lobby area.

## 1.4.45
- Added FREEZE: locks the collector in place for 2 seconds.
- Made Lucky Landing a persistent one-use rescue with a safe-floor fallback.
- FULL SOM FAEN now uses Minecraft's native Nausea camera distortion.
- Made COLOR RAIN pickups stack independently, increasing the next-round rain amount.
- Replaced the victory divider with solid underscore characters.

# Changelog

## 1.4.44
- Fixed lobby statistics sidebar refresh on dedicated multiplayer servers.
- Added a strong camera sway to FULL SOM FAEN alongside vanilla nausea.
- Kept Pumpkin Vision at exactly 10 seconds.
- Fixed Lucky Landing being cleared before the fall phase and added a void-death rescue path.

# BlockParty 1.4.36 — Match feedback and lobby profile stats

- Lobby stats include rank, personal record, podium finishes, matches played, wins and points.
- Added a chat announcement each time the round timer gets shorter, including the new round duration.
- Added a Norwegian “NÅ SPILLES” announcement with song title and artist when the match begins.
- Lowered the final countdown harp note to pitch 0.5946 in Classic and Memory Mode.
- Extended the podium fireworks presentation to 10 seconds and added vanilla Minecraft firework launch/blast sounds.
- Preserved the approved chat format: total points | BlockParty rank username ≫ message, with the requested colors.
- Preserved the exact elimination message: “Du er nå en spectator!”.
- Kept FULL SOM FAEN! (12 seconds of Nausea), round milestone messages and lobby-only statistics.
- The supplied yay.ogg is not present in the repository assets; a vanilla experience-orb cue is used for round survivors until that file is available.
- Achievements remain a future feature and are not claimed as implemented.
