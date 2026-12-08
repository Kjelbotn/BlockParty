# Serverstatus live telemetry

The current Worker source supplied for this change is the 1,290-line deployment baseline. The patched copy is delivered separately as `worker-telemetry.js`; deploy it only after reviewing the diff and setting the Worker secret `TELEMETRY_SYNC_TOKEN`.

## API contract

- `POST /internal/telemetry` — authenticated server ingestion. Header: `Authorization: Bearer <TELEMETRY_SYNC_TOKEN>`.
- `GET /telemetry` — public read-only snapshot. Reports `available:false` and `telemetry:null` if no heartbeat has arrived within 30 seconds.
- R2 object key: `status/server-telemetry.json` in the existing `MUSIC_BUCKET`.

Payload fields: `tps`, `mspt`, `cpuPercent`, `memoryUsedMb`, `memoryMaxMb`, `arenaId` (new/xmas), `round`, `phase`, `trackTitle`, `trackArtist`, `trackStatus` (playing/paused/idle).

The ingestion token must remain server-side. Never put it in website JavaScript.

## Compatibility

This is additive. Existing music state, online player heartbeat, login/logout presence, leaderboard, profile and audio endpoints remain intact. The website must display telemetry only when `available === true`; stale values are intentionally withheld.
