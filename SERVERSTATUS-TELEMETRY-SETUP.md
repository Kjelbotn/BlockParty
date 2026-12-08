# BlockParty serverstatus telemetry

Create `config/blockparty-telemetry.properties` on the Minecraft server:

```properties
endpoint=https://blockparty-live-api.rockthatclock.workers.dev/internal/telemetry
token=PASTE_THE_SAME_SECRET_AS_CLOUDFLARE_TELEMETRY_SYNC_TOKEN
```

Alternatively set `BLOCKPARTY_TELEMETRY_TOKEN` in the server process environment. Optional endpoint override: `BLOCKPARTY_TELEMETRY_ENDPOINT`. Never commit the real token or put it in browser JavaScript.

The mod sends data every 100 server ticks (about five seconds), asynchronously:
- TPS/MSPT from Minecraft's average tick time
- Java heap used/max memory
- Process CPU percentage when supported by the JVM/OS
- Most active running arena, phase, round, and active music track title/artist/status

The Worker must have secret `TELEMETRY_SYNC_TOKEN` matching the server config and the existing `MUSIC_BUCKET` R2 binding. The public website reads `GET /telemetry`; it must only display values when the response says `available: true`.

Build with Java 21 from `BlockParty-NeoForge-1.21.1/` using the repository's normal Gradle build.
