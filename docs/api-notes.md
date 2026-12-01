# Jellyfin API notes

JellyPilot uses the official Jellyfin Kotlin SDK (`org.jellyfin.sdk:jellyfin-core:1.8.0`) rather than hand-written
HTTP calls. The SDK handles the `Authorization` header, base path and JSON models. This file records what v0.1 uses,
why, and the quirks found while testing against Jellyfin 10.11.11.

## Authentication header

Every authenticated request carries:

```
Authorization: MediaBrowser Client="JellyPilot", Device="<Build.MODEL>", DeviceId="<persistent UUID>",
               Version="0.1.0-debug", Token="<access token>"
```

- The device id is a random UUID generated once and persisted in DataStore.
- The access token is stored encrypted with an AES/GCM key in the Android Keystore.
- `JellyfinAuthInterceptor` adds the same header to Coil image requests, which would otherwise be anonymous.

## Endpoints used in v0.1

| Feature | SDK call | HTTP equivalent |
|---|---|---|
| Server validation | `systemApi.getPublicSystemInfo()` | `GET /System/Info/Public` |
| Public users (optional) | `userApi.getPublicUsers()` | `GET /Users/Public` |
| Password sign-in | `userApi.authenticateUserByName(...)` | `POST /Users/AuthenticateByName` |
| Quick Connect availability | `quickConnectApi.getQuickConnectEnabled()` | `GET /QuickConnect/Enabled` |
| Quick Connect start | `quickConnectApi.initiateQuickConnect()` | `POST /QuickConnect/Initiate` |
| Quick Connect polling | `quickConnectApi.getQuickConnectState(secret)` | `GET /QuickConnect/Connect?secret=…` |
| Quick Connect sign-in | `userApi.authenticateWithQuickConnect(secret)` | `POST /Users/AuthenticateWithQuickConnect` |
| Libraries | `userViewsApi.getUserViews(userId)` | `GET /UserViews` |
| Library grid | `itemsApi.getItems(...)` | `GET /Items?parentId=…&recursive=true&…` |
| Resume row | `itemsApi.getResumeItems(...)` | `GET /Items/Resume` |
| Next Up row | `tvShowsApi.getNextUp(...)` | `GET /Shows/NextUp` |
| Latest row | `userLibraryApi.getLatestMedia(...)` | `GET /Items/Latest` |
| Item detail | `userLibraryApi.getItem(itemId, userId)` | `GET /Items/{id}` (user library variant) |
| Similar items | `libraryApi.getSimilarItems(...)` | `GET /Items/{id}/Similar` |
| Images | Generated URLs consumed by Coil | `GET /Items/{id}/Images/{type}?tag=…&maxWidth=…` |

## Playback (v0.2)

Random playback uses `GET /Items` with `ParentId`, `Recursive=true`, `IncludeItemTypes=Movie,Episode,Audio`,
`SortBy=Random`, `StartIndex=0` and `Limit=1`. Library favorites/unplayed flags are applied to the playable items
themselves. HTTP media errors are presented as server stream errors, separately from network connection errors.

For continuous random video, a second paginated `/Items` query snapshots the same parent and filters with
`IncludeItemTypes=Movie,Episode` and a stable name sort. The app shuffles that snapshot locally, retaining the
initial randomly selected video first. Subsequent playback uses the persisted order, not another random query.

| Action | SDK call / URL | Notes |
|---|---|---|
| Prepare | `mediaInfoApi.getPostedPlaybackInfo(...)` | Sends a codec-aware `DeviceProfile`, resume ticks, and direct/transcode capabilities. |
| Direct source | `GET /Videos/{id}/stream?static=true&mediaSourceId=…&PlaySessionId=…` | Played as a progressive source; if the source/decoder fails, retry once using HLS. |
| HLS fallback | Server `TranscodingUrl`, otherwise `GET /Videos/{id}/master.m3u8` | Explicit H.264/AAC HLS profile; Media3 HLS module is required. |
| External text subtitle | `GET /Videos/{id}/{mediaSourceId}/Subtitles/{index}/Stream.srt` | SRT/ASS/SSA/VTT text streams are merged with the media source; image subtitles are excluded in v0.2. |
| Start/progress/stop | `playStateApi.onPlaybackStart/onPlaybackProgress/onPlaybackStopped` | Progress is sent periodically and on pause, seek, or leaving the player. |
| Watched | `playStateApi.markPlayedItem(...)` | Marked when playback reaches approximately 90% of runtime. |

Media HTTP requests carry the normal MediaBrowser `Authorization` header, never a token in the URL. Media3 1.8 needs
`ExternalSubtitleRenderersFactory` to enable legacy SRT/ASS text decoding. Codec presence from `MediaCodecList` does
not guarantee support for every profile/bit depth; a direct-play decoder error therefore triggers the HLS fallback.

Pagination always uses `startIndex`/`limit` and `enableTotalRecordCount`. Rows request only the fields they render
(`Overview`, `Genres`, `People`, `PrimaryImageAspectRatio`), with user data and primary/backdrop images enabled.
Library grids are sorted by `DateCreated` descending and filtered to movies or series based on the library type.

## Server validation and version policy

1. Normalize the URL (default port `8096` only for a bare `http://host`, no trailing slash).
2. Reject query strings/fragments and unsupported schemes.
3. Call `/System/Info/Public`; require a non-blank server name and version.
4. Reject versions below **10.11** (the app currently targets the 10.11 SDK model; this is easy to relax).
5. Map 401/403 to `Unauthorized`, 404 to `NotFound`, TLS errors to `Tls`, and timeouts/IO to `Network`.

The test server reports its own `LocalAddress` as `192.168.1.19` even though it is reached at
`192.168.2.157:8096`. Do not trust `LocalAddress` for connectivity; use the user-entered URL.

## Quick Connect

The flow is implemented end-to-end:

1. Check `GET /QuickConnect/Enabled`.
2. `POST /QuickConnect/Initiate` returns a 6-digit code and a secret.
3. The user approves the code in an authenticated Jellyfin web UI.
4. Poll `GET /QuickConnect/Connect` every few seconds; when `Authenticated` is true, call
   `POST /Users/AuthenticateWithQuickConnect` with the secret.

It could not be manually completed during v0.1 verification because no second authenticated Jellyfin client was
opened; the UI handles unavailable/disabled Quick Connect by falling back to password login.

## SDK quirks

- **Context required**: `createJellyfin` uses the android platform module and needs an Android `Context`.
- **Caller dispatcher**: the SDK performs blocking OkHttp operations on the calling coroutine dispatcher. Repositories
  wrap calls in `withContext(Dispatchers.IO)` to avoid `NetworkOnMainThreadException`.
- **Version pin**: SDK 1.9.x is built with Kotlin 2.4 metadata and cannot be consumed by a Kotlin 2.2 compiler.
- **Response wrapper**: list responses are in `.content.items` (or `.content` for non-paginated calls), and
  `totalRecordCount` may be null when Jellyfin omits a count.
- **UUIDs**: ids are `java.util.UUID`; invalid ids must be rejected before building a request.
- **Quick Connect models**: `getQuickConnectState` returns `authenticated`, not the secret; the secret only travels
  in the URL.

## Images

`ImageUrls` builds absolute URLs with `maxWidth` and the image tag. Tags change when artwork changes, so the URL is
cache-friendly. Backdrops fall back to the poster in the UI when no backdrop tag exists. Images are loaded by Coil
through an authenticated OkHttp client; token values are redacted from HTTP logs.

## Security notes

- Cleartext HTTP is accepted **only** after `ServerUrlValidator` confirms a private/loopback/LAN host; public hosts
  require HTTPS. The Android network security config cannot express private CIDR ranges, so this is enforced in code.
- No certificate pinning yet; the app never installs a trust-all manager.
- `Authorization` and `Cookie` headers are redacted from OkHttp `BASIC` logs. Tokens are never logged.
