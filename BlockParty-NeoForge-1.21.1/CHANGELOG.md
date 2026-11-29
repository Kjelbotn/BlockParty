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

