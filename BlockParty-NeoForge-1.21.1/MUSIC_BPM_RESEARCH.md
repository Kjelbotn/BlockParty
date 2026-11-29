# BlockParty music BPM research

This document records the BPM values bundled with the main and Xmas playlists.

## Method

- Analysed the exact OGG files shipped in the BlockParty build, after the workflow's lossless-tempo-preserving loudness normalization.
- Used onset-strength autocorrelation over multiple sections of each recording, not just the first few seconds.
- Rounded the selected musical pulse to the nearest whole BPM for the playlist metadata.
- Cross-checked commercially released recordings against public tempo references where an exact artist/recording match was available.
- For half-time/double-time or triple-subdivision ambiguity, selected the pulse that best matches the musical beat of the bundled recording. These values describe the musical pulse, not every possible subdivision.
- Tracks with tempo changes, spoken intros, waltz feel, or ambiguous subdivisions should be treated as approximate; the bundled audio remains the source of truth.

## Main playlist

| Track | BPM | Basis |
|---|---:|---|
| BlockParty — Bangerfabrikken | 131 | Bundled OGG analysis |
| Odin er en alkis - Moon Edition — Bangerfabrikken | 138 | Bundled OGG analysis |
| Stille Anders [Indiepop] — Bangerfabrikken | 125 | Bundled OGG analysis |
| Hjulene på bussen (til Olli) — Bangerfabrikken | 146 | Bundled OGG analysis |
| Odin er en terrorist — Bangerfabrikken | 154 | Bundled OGG analysis |
| 2014 Launchpad Mix — Exige | 126 | Bundled OGG analysis |
| Hau Hau Hau — Bangerfabrikken | 94 | Bundled OGG analysis |
| Fest hos Toby — Bangerfabrikken | 94 | Bundled OGG analysis; half-time pulse selected |
| Konfliktpartiet — Bangerfabrikken | 142 | Bundled OGG analysis |
| HMS er best! — Bangerfabrikken | 131 | Bundled OGG analysis |
| Damer, Objekter — StianNorway | 85 | Bundled OGG analysis; variable sections |
| Vi må ikke si et ord — StianNorway | 119 | Bundled OGG analysis |
| Plastisk Kirurgi — Luxus Leverpostei | 136 | Audio analysis; public reference also reports about 136 |
| Pinkys Sang — Kaptein Sabeltann | 115 | Public tempo reference, cross-checked against bundled OGG |
| §95 — Luxus Leverpostei | 140 | Bundled OGG analysis |
| Sur Mus — Luxus Leverpostei | 79 | Bundled OGG analysis; half-time pulse selected |
| Little Girls [PedoBear] — Oingo Boingo | 172 | Bundled OGG analysis |
| Inni Hodet Ditt — BareTruls | 109 | Bundled OGG analysis |
| Odin er en alkis [Dubstep] — Bangerfabrikken | 140 | Bundled OGG analysis |
| 99 Luftballons — Nena | 97 | Public tempo reference, cross-checked against bundled OGG |
| Det Går Likar No — D.D.E. | 129 | Bundled OGG analysis |
| Dåseduft i luften — Kjell "Kjellen" Bigset | 78 | Bundled OGG analysis; waltz/half-time pulse selected |
| Pink Cloud (feat. Max Collins) — Pegboard Nerds | 164 | Bundled OGG analysis |

## Xmas playlist

| Track | BPM | Basis |
|---|---:|---|
| It's the Most Wonderful Time of the Year — Andy Williams | 68 | Bundled OGG analysis; waltz pulse selected from triplet subdivision |
| All I Want For Christmas Is You — Mariah Carey | 150 | Public tempo reference, cross-checked against bundled OGG |
| Nissen Må Skjerpe Seg — PrebzOgDennis ft. Vidar Villa | 85 | Bundled OGG analysis; half-time pulse selected |
| La Det Snø — PrebzOgDennis | 85 | Bundled OGG analysis; half-time pulse selected |
| Last Christmas — Wham! | 108 | Public tempo reference, cross-checked against bundled OGG |
| Jingle Bell Rock — Bobby Helms | 120 | Public tempo reference, cross-checked against bundled OGG |
| Spikk a Bitte Little — Travellin' Strawberries | 142 | Bundled OGG analysis |
| Spikke Sage Lime Banke — Per Asplin | 91 | Bundled OGG analysis; half-time pulse selected |
| Odin er en alkis (jul) — Bangerfabrikken | 144 | Bundled OGG analysis |
| En stjerne skinner i natt — Oslo Gospelkor | 76 | Public tempo reference, cross-checked against bundled OGG |
| The Støvel Dance — Travellin' Strawberries | 125 | Bundled OGG analysis |
| Deilig er jorden — Sølvguttene | 83 | Public tempo reference, cross-checked against bundled OGG |
| Svingensongen — Jul i Svingen | 140 | Bundled OGG analysis; half-time alternative also detected |
| Mamsen og Lillegutt — Jul i Blåfjell | 125 | Bundled OGG analysis |
| Den lure nissen — Jul i Svingen | 106 | Bundled OGG analysis |
| Julekveldsvisa — D.D.E. | 89 | Bundled OGG analysis |
| Rockin' Around The Christmas Tree — Brenda Lee | 142 | Public tempo reference, cross-checked against bundled OGG |

## External cross-checks

- [Pinkys Sang — GetSongBPM](https://getsongbpm.com/song/pinkys-sang/GRL6rK)
- [Plastisk Kirurgi — ChordU](https://chordu.com/chords-tabs-luxus-leverpostei-plastisk-kirurgi-id_SbAp3-JgA40)
- [99 Luftballons — SongData](https://songdata.io/track/2IJftBfq7pJ43tfnOR0RB3/99-Luftballons-by-Nena)
- [Last Christmas — Tunebat](https://tunebat-production-ui.azurewebsites.net/Info/Last-Christmas-Wham-/2FRnf9qhLbvw8fu4IBXx78)
- [Jingle Bell Rock — American Heart Association](https://www.heart.org/en/news/2024/12/11/walking-in-a-rhythmic-wonderland-with-holiday-songs-that-could-help-save-lives)
- [All I Want for Christmas Is You — BPM reference](https://joebennett.files.wordpress.com/2017/12/musical-and-lyric-traits-in-the-uk_s-favourite-christmas-songs1.pdf)
- [En stjerne skinner i natt — SongBPM](https://songbpm.com/%40oslo-gospel-choir/en-stjerne-skinner-i-natt-934f16dc-2b3a-48c2-bc62-c12cfd8ba50d)
- [Deilig er jorden — SongBPM](https://songbpm.com/%40solvguttene/deilig-er-jorden-txfo8)

## Maintenance rule

Every active playlist entry must have a BPM between 60 and 220. The build workflow rejects missing or zero BPM values so a new song cannot silently fall back to the old generic 40 BPM light pulse.
