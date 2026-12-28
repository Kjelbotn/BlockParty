# BlockParty built-in music

All BlockParty music is shipped inside the mod JAR and played locally by Minecraft's sound engine. Clients joining a server must have the BlockParty mod installed; no browser player or external audio website is required.

## Playlists

- **Main / Classic:** the 32 tracks listed in `src/main/resources/assets/blockparty/music_playlist.json`.
- **Xmas:** the 18 tracks listed in `src/main/resources/assets/blockparty/xmas_music_playlist.json`.
- **Custom slots:** `custom_1` through `custom_8`, included as eight reserved extension slots.

The OGG audio files live in `src/main/resources/assets/blockparty/sounds/music/`. Playlist IDs must match the OGG filename without the extension and the corresponding `music_<id>` sound event.

## Audio playback and synchronization

The server selects the track and sends a `MusicControlPayload` to each participating client. The client plays the bundled sound locally through Minecraft's Records category. The shared start timestamp keeps players synchronized. Pause/resume controls pause the active audio channel without restarting the song, allowing it to continue from the same playback position when the dance floor returns.

The game uses the track duration to manage match playback. Main-playlist BPM and `beatOffsetMs` values are used by the music-reactive StageBox lighting integration.

## Adding or changing a track

1. Add the OGG file to `src/main/resources/assets/blockparty/sounds/music/`.
2. Add or update the track entry in the appropriate playlist JSON.
3. Add a matching `music_<id>` event to `src/main/resources/assets/blockparty_music/sounds.json`, pointing to `blockparty:music/<id>`.
4. Register that event in `ModSounds.java` and add the track to `MusicTrackManager.java`.
5. Ensure the build workflow includes the file in its normalization and verification lists.

The GitHub Actions workflow normalizes enabled playlist tracks to stereo Vorbis at 44.1 kHz, checks that each file decodes and contains audio, measures the duration, and verifies that the finished mod JAR contains the OGG files.
