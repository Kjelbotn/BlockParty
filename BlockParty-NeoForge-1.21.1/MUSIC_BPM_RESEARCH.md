# BlockParty main-arena BPM and beat-phase analysis

This file documents the 23 tracks that play in the main BlockParty arena, where StageBox lighting is installed. The Xmas playlist is intentionally outside this lighting analysis because the Xmas arena has no StageBox fixtures.

## Analysis source and method

- Analysed the exact OGG assets extracted from the successful BlockParty 1.5.32 build artifact. These are the normalized files that ship in the mod, not unrelated streaming versions.
- Decoded the audio to mono for analysis and calculated spectral-flux onset strength.
- Used onset-envelope autocorrelation over each complete recording, then repeated the analysis over the opening, middle, and closing sections (up to 30 seconds per section).
- Chose a whole-number working BPM from the strongest consistent pulse. Half-time/double-time alternatives are noted where the onset pattern supports more than one musical interpretation.
- Estimated each track's initial beat-grid phase from the onset envelope. `beatOffsetMs` is the estimated time from the start of the OGG to the first beat-grid pulse; it is rounded to 10 ms in the manifest and converted to Minecraft ticks at runtime.
- These are signal-analysis estimates, not a claim of perfect human-verified tempo transcription. Songs with changing tempo, sparse intros, swing, or half/double-time ambiguity need listening confirmation against the in-game light output.

## Main playlist

| Track ID | Working BPM | Beat offset | Notes |
|---|---:|---:|---|
| `bangerfabrikken` | 129 | 380 ms | Strong, consistent ~129 BPM pulse |
| `odin_moon` | 136 | 260 ms | 68 BPM half-time alternative; 136 selected |
| `stille_anders` | 123 | 480 ms | Sections vary around 123–129; 123 is full-track estimate |
| `hjulene_pa_bussen_olli` | 144 | 360 ms | ~144 BPM; 72 BPM half-time alternative |
| `odin_terrorist` | 152 | 60 ms | ~152 BPM; 78 BPM half-time alternative |
| `exige_2014_launchpad_mix` | 129 | 280 ms | Consistent ~129 BPM autocorrelation |
| `hau_hau_hau` | 92 | 380 ms | 92 BPM pulse; 185 BPM double-time alternative |
| `fest_hos_toby` | 96 | 50 ms | ~96 BPM; section estimates vary slightly |
| `konfliktpartiet` | 144 | 150 ms | Strong ~144 BPM pulse |
| `hms_er_best` | 129 | 390 ms | Strong ~129 BPM pulse |
| `stianorway_damer_objekter` | 65 | 710 ms | ~65 BPM dominates; ~129 BPM double-time alternative |
| `stianorway_vi_maa_ikke_si_et_ord` | 118 | 170 ms | ~118 BPM in middle/closing sections |
| `luxus_leverpostei_plastisk_kirurgi` | 136 | 150 ms | ~136 BPM; 68 BPM half-time alternative |
| `kaptein_sabeltann_pinkys_sang` | 118 | 150 ms | ~118 BPM in the bundled recording |
| `luxus_leverpostei_195` | 144 | 40 ms | ~144 BPM; 70 BPM half-time alternative |
| `luxus_leverpostei_sur_mus` | 78 | 150 ms | ~78 BPM; 162 BPM double-time alternative |
| `oingo_boingo_little_girls_pedobear` | 172 | 220 ms | Strong ~172 BPM pulse; 86 BPM half-time alternative |
| `inni_hodet_ditt` | 108 | 80 ms | ~108 BPM |
| `odin_alkis_dubstep` | 144 | 150 ms | ~144 BPM; 70 BPM half-time alternative |
| `nena_99_luftballons` | 96 | 220 ms | ~96 BPM in most sections; later section differs |
| `det_gar_likar_no` | 129 | 260 ms | Strong ~129 BPM; 65 BPM half-time alternative |
| `daseduft_i_luften` | 78 | 510 ms | ~78 BPM; later section has additional subdivisions |
| `pink_cloud` | 83 | 390 ms | ~83 BPM half-time pulse; ~162 BPM double-time alternative |

## Runtime synchronization

- The main playlist stores both `bpm` and `beatOffsetMs`.
- `MusicTrackManager` converts the phase offset to 50 ms server ticks.
- StageBox uses the selected track's elapsed playback clock, subtracts the track-specific beat offset, and retains fractional ticks-per-beat (`1200 / BPM`) rather than rounding the beat length.
- Fixtures use different subdivisions (every beat, every second beat, every fourth beat, and offbeat accents), but all subdivisions derive from the same track clock.
- StageBox control is updated every server tick (20 Hz), giving a 50 ms control-update interval; the actual visible flash also depends on StageBox's client-side rendering and audio playback scheduling.

## Maintenance

Every main-arena track must have:
- `bpm`: integer from 60 to 220.
- `beatOffsetMs`: integer from 0 to 5000.

The build workflow rejects main-arena tracks missing either value. Xmas playlist tracks do not need BPM metadata for StageBox because the Xmas arena has no StageBox lighting.
