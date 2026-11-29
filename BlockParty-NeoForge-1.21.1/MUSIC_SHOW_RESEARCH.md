# Main-playlist StageBox show direction

## What changed

The StageBox controller now receives the selected track ID as well as the existing BPM, beat offset and elapsed playback clock. The main playlist has a bundled `music_show_profiles.json` envelope for each of its 23 tracks.

The profiles were measured from the exact OGG files extracted from the BlockParty 1.5.34 build artifact. Each recording was decoded to mono, divided into ten-second windows, measured using RMS amplitude, and normalized within that track. The resulting 0–100 envelope is interpolated between windows to avoid abrupt lighting changes.

## How the show uses it

- Each track has a stable lighting identity: a distinct colour family and a repeatable movement character.
- Quiet passages use restrained brightness and slower movement.
- Mid-energy passages use the regular beat pulse and staggered fixture choreography.
- High-energy passages open all managed Stage Lights, increase brightness, accelerate colour changes, and increase Spark Fountain intensity.
- BPM and beat offset still come from the selected track and remain the timing source for beat pulses and phrase changes.
- Energy envelopes follow the same elapsed song clock as the music, so pauses during floor transitions do not advance the show.

## Important interpretation note

The profiles describe measured audio energy, not verified lyrical structure. A loudness envelope can highlight builds, breakdowns and likely chorus/drop sections, but it cannot reliably identify verse, chorus or bridge by itself. The current implementation therefore changes the show with the music's measured dynamics without falsely labelling every peak as a chorus.

A later refinement can add hand-verified section markers for songs where the exact verse/chorus boundaries are known. Those markers should be based on listening to the shipped OGG, not guessed from BPM or loudness alone.

## Coverage

The profiles cover all 23 tracks in `music_playlist.json`. The Xmas playlist is intentionally excluded because the Xmas arena does not use StageBox fixtures.
