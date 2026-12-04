# Architecture

JellyPilot v0.2 is a single-module Android application (`:app`) written in Kotlin with Jetpack Compose and
Material 3. The package layout mirrors the target architecture described in the README so that Gradle modules can
be split later without moving code.

## Layers

```
feature (Compose screens + ViewModels)
        ↓ use cases
domain (models + use cases)
        ↓ repository interfaces
data (Jellyfin DTO mapping, repositories, Paging 3)
        ↓
core (network, security, storage, design system, navigation, utilities)
```

Dependency inversion is handled by Hilt: repositories are declared in `data/repository`, bound in
`RepositoryModule`, and consumed by use cases/ViewModels through interfaces. ViewModels never call the Jellyfin SDK
directly.

### Responsibilities

| Package | Responsibility |
|---|---|
| `core/common` | `AppResult`/`AppError`, coroutine dispatcher qualifiers |
| `core/designsystem` | OLED dark and light themes, Inter typography, shapes, `PosterCard`, `HeroBanner`, shimmer skeletons, empty/error states |
| `core/navigation` | Type-safe routes, single `NavHost`, five-tab bottom bar, back-stack rules |
| `core/network` | SDK factory, authenticated OkHttp/Coil clients, image URL builder, server URL validation and security policy |
| `core/security` | Keystore-backed AES/GCM token store and in-memory `SessionManager` |
| `core/datastore` | Non-secret preferences (theme, onboarding flag, server metadata, persistent device id) |
| `core/database` | Room cache of item details (JSON payload, timestamp) |
| `core/util` | duration/progress formatting and shared media labels |
| `data/model` | Jellyfin SDK DTO → domain mapping |
| `data/repository` | Auth, library, item and server repositories; all SDK calls run on `Dispatchers.IO` |
| `data/repository` | Playback preparation (`/Items/{id}/PlaybackInfo`), status reporting, and watched marking |
| `data/paging` | Paging 3 source over `/Items` |
| `domain/usecase` | `ValidateServer`, `SignIn`, `GetLibraries`, `GetHomeRows`, `GetItemDetail` |
| `feature/*` | Onboarding, add-server, login, home, library, detail, search placeholder, pilot placeholder, profile |

## State and data flow

Screens observe an immutable `UiState` exposed as `StateFlow`; actions are passed as lambdas to stateless
composables. One-shot navigation is expressed with callbacks (`onSignedIn`, `onOpenItem`, …). Errors are mapped to
`AppError` (`Network`, `Unauthorized`, `NotJellyfin`, `ServerTooOld`, `NotPrivateAddress`, …) so every screen can
offer a translated, actionable message.

Home loads Resume, Next Up and Latest concurrently with `async`; each row is optional, so a single failing endpoint
does not blank the whole page. Library items use Paging 3 (`LibraryPagingSource`) and survive configuration changes.

The optional all-account home uses `FederatedCatalogRepository` (also shared by search), never changes the active
session while fetching, and groups rows by server/user identity. At most two accounts load concurrently, with a
20-second account timeout, partial-row status, independent retries, and retained rows after refresh failures.
Remote opening requires confirmation and verified activation before account-scoped detail navigation.
Coil artwork requests carry public account markers, stripped by `JellyfinAuthInterceptor` before transmission;
the interceptor resolves credentials on the network thread. Scoped cache keys include server/user identity.
Image authentication requires matching scheme, host, port and base path; image redirects are disabled.
Version 0.2.8 validation: 125 JVM tests and 28 instrumented tests on Android 15, plus ktlint, detekt and lint.
Real home rows/artwork from two saved accounts and confirmed remote detail opening were checked on the phone;
no playback or watched-state mutation was requested by this check. Merged library browsing remains future work.

Version 0.2.9 adds an all-account library index (`FederatedLibraryViewModel`) using isolated `/Users/{id}/Views`
requests through the same repository. It retains source identity even for identical library IDs, limits concurrent
accounts to two, times out each source after 20 seconds, and supports independent retries and retained stale lists.
Choosing a remote library requires confirmation and verified activation before navigation. Saved tabs are cleared
after switching; `LibraryBrowseRoute` creates a fresh active-account library ViewModel with the requested library ID
in its SavedStateHandle. A missing requested library reports NotFound instead of silently choosing another one.
The browse screen labels the origin account and retains existing paging, filters, artists and random playback.
This is a grouped library index, not a merged media grid. The default active-account screen remains available.
Validation: 136 JVM tests, 30 instrumented tests on Android 15, ktlint, detekt and lint. Real checks covered both
accounts' library lists, confirmed remote film browsing, return to the original account's requested music library,
and Artists → Albums → Tracks without starting playback, downloads or watched-state mutations.

### Jellyfin playlists (0.2.10)

`PlaylistRepository` scopes every read and write to the captured active server/user; an account mismatch returns
Unauthorized before any request. Calls use the authenticated SDK on the IO dispatcher. Creation explicitly requests
audio media type, private visibility and no extra shares. Playlists and entries load in pages of 50.
`PlaylistViewModel` serializes writes against loading, keeps existing entries after failure and never retries a write
automatically. Creation opens the new playlist in management mode. Album additions use Jellyfin's album expansion;
the server may ignore additions already present. Removal and ordering use `PlaylistItemId`, not the underlying media
UUID, preserving distinct occurrences of duplicate tracks. Whole-playlist deletion rechecks that the target is a
Playlist before calling the delete endpoint; ordinary audio/video files cannot be deleted through this action.
Additions, removals and whole-playlist deletion have confirmation dialogs. Naming and sharing edits remain future work.

Music playback loads all playlist pages before replacing the local queue, preserving order and duplicate audio items.
An empty or interrupted catalogue is not replaced with the selected track alone. The owner is checked again before
binding the resulting queue, and normal local queue persistence/repeat/shuffle behavior is retained. An already-playing
queue is a snapshot: remote playlist edits do not mutate it. This is not an offline playlist download.

Validation: 147 JVM tests and 33 Android 15 instrumented tests, ktlint, detekt and Android lint. HTTP simulation covers
private creation, source authentication, entry-ID mutations, pagination, duplicates and deletion type checks; ViewModel
tests cover serialized submission and failed mutations. UI tests cover correct duplicate occurrence selection and
disabled actions while busy or missing an add source. Real-device checks created a disposable private playlist, added
two tracks, reordered and removed entries, played one track then paused, and deleted only that test playlist. Readding
an existing track was ignored by the tested Jellyfin server. Album expansion is covered by request construction/tests,
not a real album addition. The existing offline test file remained present at 4,071,639 bytes.

### Offline artwork (0.2.11)

`DownloadArtwork` stores optional `.artwork` sidecars in the same private no-backup directory as media. It reuses the
bounded, cancellable `DownloadTransfer` engine with a maximum of 2 MiB per sidecar, the existing 64 MiB free-space
reserve and an eight-second call timeout. Image authentication requires the exact source account and matching URL
scheme/host/port/base path; redirects are disabled. Sources come from saved artwork URLs, or the album/item Primary
image endpoint for older metadata without image URLs. Requests ask for a reduced JPEG; validation accepts JPEG, PNG
and WebP with dimensions no larger than 2048×2048. A staged file is validated before its atomic final rename.

Media becomes Ready before optional artwork fetching so an image failure or cancellation cannot invalidate or force
redownloading the original. A Ready worker only fetches artwork. Explicit artwork retries use the original WorkManager
network constraints and existing two-slot limit, without placing credentials in task input. Existing downloads are not
automatically backfilled. The additive artwork-status field has a default for old indexes; local file URIs are transient,
resolved on IO and not serialized. The download UI filters by owner; playback resolves local media/artwork only after
owner checks. Missing/corrupt artwork yields no URI and offers a retry, never
remote image fallback during offline display/playback. Deleting a download removes its artwork and staging files under
the same download mutex. Offline music metadata and queue restoration resolve artwork from the owned local download.

Validation: 155 JVM tests, 35 Android 15 instrumented tests, ktlint, detekt and Android lint. HTTP tests cover size limits
including chunked bodies, redirects, authorization, fallback URLs, staging cleanup and optional failure. Device tests
cover actual image decoding, invalid/corrupt image handling, local queue restoration, owner isolation and sidecar deletion.
A real roughly 4 MiB test copy of a track received a 46,943-byte image through the artwork-only retry; playback and
paused restoration after process death displayed it correctly. Only that new test copy and its sidecar were removed.
The older 4,071,639-byte file remains unchanged: its user ID differs from the active account despite the same display
name, so it was neither exposed nor reassigned. No device network, VPN or lock settings were changed. External offline
subtitles and reduced-quality media downloads remain future work.

Detail is cache-first: the Room payload is rendered immediately when present, then refreshed from
`/UserLibrary/Items/{id}` and similar items.

The player asks Jellyfin for a `PlaybackInfo` plan, prefers direct play/remux, uses HLS when necessary, and retries
with HLS after a direct-source decoder or source error. Playback progress is reported asynchronously.

## Navigation

- Single `NavHost` in `MainActivity`, type-safe routes (`@Serializable` data objects/data classes).
- Splash is kept as the anchor while onboarding/session restore runs.
- Add-server and onboarding exit the activity on back; login returns to add-server; login success clears back to
  splash; logout clears to add-server and wipes the in-memory session.
- Five top-level destinations: Accueil, Bibliothèque, Recherche, Pilote, Profil. Search and Pilot are polished
  placeholders in v0.1 (roadmap v0.3/v0.7).

## Storage and security

- Access token: AES/GCM key generated in the Android Keystore, stored encrypted in a private preferences file.
  Tokens are never written to logs, DataStore, Room or git.
- Device id: random UUID persisted in DataStore and reused in the `Authorization: MediaBrowser …` header.
- Non-secret session metadata (server name/version, user id/name) is stored in DataStore so the app can restore
  without asking for the password.
- HTTP: the network security config allows cleartext because Android cannot express private IP ranges, but
  `ServerUrlValidator` only accepts cleartext for loopback, RFC 1918/link-local, CGNAT/Tailscale, `*.local`,
  `*.ts.net` and single-label LAN hosts. Public hosts require HTTPS and the UI shows a warning for cleartext.
- No trust-all certificate logic and no telemetry.

## Cache

Room stores a serialized detail payload with the item id and timestamp. Reads are cache-first; writes happen after a
successful network refresh. A 30-day purge keeps the cache bounded. v0.1 intentionally caches details only, not
images or playback data.

## Design decisions

- **Jellyfin SDK 1.8.0**: 1.9.x is compiled with Kotlin 2.4 metadata, incompatible with the Kotlin 2.2 toolchain.
- **SDK on IO**: the SDK performs blocking OkHttp work on the caller dispatcher; every repository call is wrapped in
  `withContext(io)`. Creating the SDK needs an Android `Context` (android platform module), injected by Hilt.
- **No public user picker by default**: some Jellyfin servers do not expose public users, so login always supports
  username/password and additionally shows public users and Quick Connect when available.
- **Theme label**: dark mode is called “Sombre”/“Dark” to fit the segmented control; the OLED note below the control
  documents the true-black background.
- **Pragmatic detekt limits**: composable functions are naturally long; `LongMethod` is raised to 250 and
  `LongParameterList` to 12 instead of suppressing every screen.

## Music playback (initial implementation)

Music libraries display albums; album details list tracks in disc/track order. `MusicRoute` opens a queue-backed
Media3 controller. `MusicService` owns ExoPlayer and a MediaSession independently of navigation, with audio focus,
headphone-disconnect pause, media notification, lock-screen controls, and previous/next commands. A title shortcut
above the bottom navigation reopens the active queue. Logout, server changes and video playback stop the music
service so old credentials and concurrent playback are not retained.

Audio currently uses authenticated direct streaming (`/Audio/{id}/stream?static=true`). Formats unsupported by the
device show an error; audio transcoding fallback, Jellyfin music progress reporting and offline
playback remain follow-up work. This does not complete all of roadmap v0.4.

The mini-player exposes play/pause and returns to the active queue without restarting it. Shuffle and repeat
(off/all/one) are delegated to Media3 so system commands and the UI share the same playback state.

## Catalogue and series improvements

`SearchViewModel` debounces input, cancels superseded requests and rejects stale responses. Search uses paginated
`/Items` requests, with movie/series/album/audio filters and explicit loading, empty, retry and load-more states.
Library paging sources are recreated when sorting or favorite/unplayed filters change; filtering is server-side.
Favorite/watched mutations update detail state only after a successful server response and refresh the cached item.
Cancellation exceptions propagate through API mapping; SDK timeouts are mapped to network errors.

Random playback requests one playable item from `/Items` with recursive parent scope, movie/episode/audio types,
`SortBy=Random`, and optional favorite/unplayed filters. It never samples only the currently loaded page. A series
or season therefore resolves to an episode, and an album resolves to a track. Music starts at that track with its
album queue shuffled. Empty/error
responses do not navigate. Library selection/filter changes invalidate a pending random result.

Random video playback builds a complete paginated snapshot of eligible movies/episodes under the selected parent,
keeps the already selected title first, deduplicates ids, and shuffles the remaining titles once. The snapshot is
persisted in DataStore with a queue UUID and server/user ownership, without credentials. Navigation carries only
the current item, scope/filter flags and queue UUID, avoiding oversized Android saved-state bundles. Each next
player resolves the same snapshot rather than drawing a new random item. The queue stops after its last title;
there is no automatic repeating cycle. One active random video queue is retained, and logout removes it.

The player displays position/total and exposes manual next, including on media errors. End of playback offers a
cancellable countdown to the next queued video, taking precedence over the normal next-episode order. Errors do
not auto-skip indefinitely; the user can skip or retry. Missing/mismatched snapshots show a queue error rather than
silently reshuffling. The activity restores its Jellyfin session before composing a restored navigation stack,
so process recreation does not construct players with empty authentication headers.

Search history is recorded when a result is opened, capped at ten unique case-insensitive terms, and namespaced by
server URL and user id. It is shown for an empty query and can be cleared. Saved servers contain only URL, server
name and username in DataStore. Selecting one pre-fills the connection dialog but still requires authentication;
no passwords or additional unencrypted tokens are stored. Forgetting a saved address does not disconnect the
active session. Full encrypted multi-account session switching and LAN/Tailscale address aliasing remain pending.

Video buffering times out after 60 seconds instead of leaving a spinner indefinitely. Normal episode playback looks up
the next sibling episode and offers a cancellable 10-second countdown at completion. Crossing season boundaries
and full automatic episode-chain device verification remain follow-up work.

## Testing

### UI polish and queue editing

- Music uses a square artwork panel with a placeholder and a subtle backdrop tint sampled from the artwork,
  icon-based transport controls, buffered/loading/error states and an editable queue sheet. Scrubbing commits a
  single seek when the gesture ends. The mini-player includes artwork, artist, progress, play/pause and next.
- Music queue removal/reordering uses Media3 playlist commands without rebuilding the player. The selected track
  is highlighted. While shuffle is active, the sheet identifies album order and offers to disable shuffle before
  reordering. Removing a queue item never deletes server media.
- Video queue editing is restricted to future entries. Changes retain the queue id and consumed prefix, persist
  before enabling next playback, and update the next target. Countdown is deferred while a sheet is open or an
  edit is being saved. Current/past entries cannot be removed or moved back into upcoming playback.
- Detail actions are grouped near play. Seasons/episodes use thumbnail cards with duration, watched status and
  progress; tracks use compact numbered rows. Audio disc/track indices are not formatted as TV episode numbers.
- Music libraries use square covers. Sorting/filtering moved into a scrollable draft/apply/reset sheet; the
  toolbar summarizes active options. Loaded-page counts are no longer presented as catalogue totals.
- Visual references and review instructions are in `docs/design/reference/`. These are reviewed device captures,
  not automated pixel-perfect golden tests. Instrumented tests cover filter confirmation/reset, large fonts,
  queue menus and nested card actions; JVM tests cover queue edit invariants and music transport behavior.

- JVM: JUnit 5 tests cover URL validation, formatters, DTO mappers and Login/Home/Library/Detail ViewModels.
- Instrumented: one Compose test drives `LoginScreen` with mocked repositories and verifies the sign-in callback.
- Commands: `./gradlew testDebugUnitTest`, `scripts/test-device-ui.sh <adb-serial>`,
  `./gradlew ktlintCheck detekt`.
# Qualité, accès et recherche multi-serveurs

## Ordre normal des épisodes et artistes musicaux

`NextEpisodeResolver` utilise les métadonnées `seriesId`/`parentId` de l’épisode, les enfants paginés de la saison puis ceux de la série. L’ordre ne dépend pas de Next Up ou du statut vu : aucun épisode vu n’est sauté implicitement. À la fin d’une saison normale, les saisons de numéro supérieur sont parcourues dans l’ordre ; les saisons vides sont ignorées, mais une erreur arrête la résolution et permet de réessayer. Une saison spéciale 0 ne bascule pas dans les saisons normales. Un épisode absent de ses propres frères ne provoque pas de saut arbitraire. Chaque lecture de liste revérifie le propriétaire de session, sans mutation de progression ni de statut vu.

Les erreurs de préchargement sont visibles dans les contrôles du lecteur normal. Le compte à rebours existant reste annulable et bloqué en arrière-plan/PiP. Son titre inclut la saison et le numéro d’épisode. Le hors-ligne et les files aléatoires conservent leurs périmètres et ne déclenchent pas cette résolution.

`MusicBrowseRepository` utilise `/Artists/AlbumArtists` avec parent et utilisateur pour les artistes d’album. Leurs albums sont interrogés avec `AlbumArtistIds`, `MusicAlbum` et le même parent. Les routes portent uniquement bibliothèque/artiste/nom ; la lecture reste attachée au compte actif. `MusicBrowseViewModel` annule les anciennes recherches, contrôle une génération et conserve un offset brut indépendant du dédoublonnage des résultats. Les cartes déjà reçues restent présentes lors d’une erreur de pagination.

Validation : tests de frontière entre saisons, fin de série, spéciaux, saison vide, échec réseau et changement de compte ; requêtes SDK vérifiées sur serveur HTTP simulé pour les paramètres de bibliothèque/artiste ; parcours et erreurs testés en Compose sur téléphone. Le serveur réel configuré étant indisponible pendant ce jalon, le parcours artistes/albums et l’enchaînement réel entre saisons restent à vérifier à son retour, sans modifier la configuration réseau du téléphone.

## Téléchargements originaux et lecture locale

### Ajout par album/saison

`DownloadBatchViewModel` prépare tous les enfants paginés avant de proposer la confirmation, filtre morceaux/épisodes selon le parent et déduplique leurs identifiants. Préparer ou fermer le dialogue ne crée aucune tâche. La confirmation revérifie le propriétaire ; le dépôt contrôle à nouveau le serveur et l’utilisateur sous verrou d’ajout.

Le plan pur `planDownloadBatch` ignore les entrées déjà en attente, en cours ou en suppression et les fichiers complets réellement présents. Un fichier Ready manquant est remis en attente. Les entrées annulées/échouées réutilisent leur UUID, leur validateur et leurs octets partiels. L’index est mis à jour en lot puis les tâches uniques sont programmées sans interruption liée à la fermeture de l’écran ; les données de tâche ne portent toujours que l’UUID du fichier. Ce n’est pas une transaction distribuée atomique avec WorkManager face à un arrêt brutal du processus.

`DownloadSlots` limite à deux les transferts réseau dans le dépôt singleton, y compris les ajouts individuels. Les workers en attente peuvent être différés par Android. L’annulation groupée porte sur des UUID sélectionnés et revérifie atomiquement leur compte et leur statut dans le DataStore : Ready, comptes étrangers et nouvelles demandes ne sont pas annulés. Les données partielles sont conservées et aucune suppression de fichiers n’est implicite.

Validation : tests de planification/dédoublonnage, refus de confirmation avant préparation ou après changement de compte, annulation de préparation, borne de concurrence et libération des créneaux, annulation sélective dans un index de test isolé. Sur téléphone, les aperçus d’un album de 12 morceaux et d’une saison de 6 épisodes ont été vérifiés puis annulés sans lancer de lot réel volumineux.

`DownloadRepository` crée une entrée propriétaire serveur/utilisateur et une tâche WorkManager unique. Les données de tâche contiennent uniquement l’UUID du téléchargement ; les en-têtes authentifiés sont reconstruits en mémoire depuis la session active ou son accès chiffré. Le transfert GET `/Items/{id}/Download` utilise un client sans journalisation des en-têtes et sans redirection. Aucun jeton ni URL de streaming n’est conservé dans l’index DataStore des téléchargements.

Le stockage est privé (`noBackupFilesDir/downloads`), avec noms UUID contrôlés. Les octets sont écrits dans `.part`, puis synchronisés et renommés en `.media` avant de marquer l’entrée disponible. L’espace restant est vérifié avant et pendant l’écriture avec réserve de 64 Mio. Les fichiers partiels ne sont jamais proposés au lecteur. Une reprise avec ETag fort utilise Range/If-Range ; les réponses 206 incohérentes sont rejetées, et une réponse 200 remplace le partiel au lieu de l’allonger. La fermeture d’un transfert annulé annule aussi l’appel HTTP pour débloquer les lectures réseau.

WorkManager applique la contrainte UNMETERED par défaut et peut effectuer deux nouvelles tentatives après un échec réseau. Le worker long utilise un service de premier plan dataSync et une notification de progression. La suppression marque l’entrée, annule la tâche puis attend son verrou de fichier avant d’effacer les fichiers et l’index. Un morceau local en lecture est arrêté avant suppression pour ne pas conserver un descripteur ouvert. Les autres comptes et les fichiers du serveur ne sont jamais supprimés.

Les routes portent un UUID de téléchargement et l’identifiant du média, pas un chemin ni un jeton. L’accès local revérifie le propriétaire, le statut Ready et la longueur du fichier. `PlaybackRepositoryImpl` construit le plan vidéo depuis cet index sans appeler Jellyfin ; les lecteurs utilisent DefaultDataSource pour les URI file. Les rapports de lecture et le marquage vu distants sont désactivés pour ces plans. La musique conserve l’UUID local dans ses métadonnées et son snapshot, puis résout à nouveau le fichier autorisé lors d’une restauration.

Tests : transferts HTTP simulés (reprise, remplacement, redirection, espace, annulation), vidéo H.264 générée lue sur téléphone sans appel au client Jellyfin, isolation de comptes et suppression dans un répertoire de test distinct. Le parcours réel est vérifié avec un petit MP3, sans changer les réglages réseau du téléphone. Le téléchargement de grosses vidéos, les restrictions de chaque constructeur et les longues interruptions système restent à éprouver plus largement.

## Picture-in-Picture vidéo

`VideoPipController` appartient à l’activité et configure le ratio vidéo dans les limites Android, l’entrée automatique et une action lecture/pause via PendingIntent immuable et récepteur non exporté. Android 12+ utilise l’auto-entrée système ; Android 8–11 utilise `onUserLeaveHint`. Seul un lecteur vidéo préparé, non terminé et sans erreur est éligible. Une pause autorise l’entrée manuelle, mais pas l’entrée automatique avec Accueil.

L’activité déclare le support PiP et prend en charge les changements de taille/orientation sans recréation. Le lecteur et sa surface restent les mêmes ; les overlays Compose, feuilles, erreurs et compte à rebours sont masqués dans la petite fenêtre. Les sous-titres natifs du PlayerView restent disponibles. La lecture continue lorsque l’activité est visible en PiP (état STARTED/PAUSED), tandis que ON_STOP conserve la pause de sécurité existante, notamment lorsque la fenêtre n’est plus visible. La fermeture du lecteur libère sa configuration PiP et désactive l’auto-entrée sur les autres écrans.

L’expansion restaure les contrôles plein écran. L’enchaînement automatique est différé jusqu’à cette expansion ; aucune navigation vers un autre épisode n’est déclenchée depuis la petite fenêtre. Les réglages système PiP du téléphone ne sont pas modifiés par l’app ou les tests.

## Recherche fédérée

`FederatedSearchRepository` interroge les sessions chiffrées sans modifier la session active. Chaque requête utilise son propre couple URL/jeton. Les résultats `SearchHit` portent une origine publique `SearchAccount` (serveur + utilisateur), jamais un jeton. L’identifiant de liste combine l’origine et l’identifiant Jellyfin ; les identifiants identiques de deux sources ne sont pas fusionnés.

Le ViewModel annule les requêtes obsolètes et conserve une génération, un curseur brut et une erreur par source. Les réponses sont publiées indépendamment : un serveur lent n’empêche pas d’afficher les résultats d’un autre. Retry reprend seulement le curseur de la source choisie, sans refaire les pages des autres. Une page vide termine la source, même si son total est incohérent.

La lecture multi-serveurs n’est pas simultanée : une ouverture distante demande confirmation, vérifie le compte sur `/Users/Me`, puis active la session et reconstruit la navigation. Les piles d’onglets sauvegardées sont effacées à la bascule pour ne pas restaurer des écrans d’un autre compte. Le service musical reconstruit son lecteur authentifié lorsqu’un nouveau contrôleur appartient à une autre session. Les clés de cache des fiches utilisent désormais `serveur|utilisateur` dans la colonne historique `serverUrl` ; les anciennes entrées serveur-seul sont ignorées et purgées au TTL habituel, sans migration destructive de base.

L’accueil et les bibliothèques restent propres au compte actif. La validation multi-source utilise deux serveurs HTTP simulés avec de faux jetons ; les tests sur téléphone vérifient l’interface et la recherche du serveur réellement configuré, pas des accès d’amis non fournis.

## Reprise musicale locale

`MusicQueueStore` conserve un snapshot dans un DataStore séparé : serveur/compte propriétaire, identifiants et métadonnées des pistes, index, position, répétition et permutation de lecture aléatoire. Aucun jeton ni URL de streaming n’y est stocké. Les URLs sont reconstruites depuis la session active à la restauration ; les snapshots d’un autre serveur/compte sont ignorés.

`MusicQueuePersistence` capture le lecteur sur le thread principal, met en cache les métadonnées et sérialise les écritures sur IO via un canal confluent. Les principales commandes et un intervalle de cinq secondes déclenchent un checkpoint ; la fermeture du service envoie un dernier checkpoint. Un arrêt brutal peut perdre les dernières secondes. Une file vide efface le snapshot. La restauration n’écrase jamais un lecteur déjà rempli et ne lance pas l’audio automatiquement. `MusicResumeEffect` lie le service sur les destinations authentifiées pour afficher la file restaurée dans le mini-lecteur.

Le chargement aléatoire expose son état séparément de celui du flux : les pages déjà ajoutées restent jouables si le catalogue échoue. La restauration conserve les pistes effectivement chargées ; elle ne reprend pas une pagination interrompue. Un flux bloqué en buffering pendant environ 45 secondes est arrêté avec une action Réessayer, sans modifier les réglages réseau du téléphone.

- `PlaybackRequest` porte la qualité, la position et les pistes choisies. Les profils limités désactivent la copie des flux et imposent H.264/AAC, résolution et budget audio/vidéo sur le flux HLS négocié. Original conserve la négociation habituelle.
- Le lecteur prépare un nouveau plan avant de remplacer le flux ; un échec de négociation conserve le précédent. Un échec pendant le chargement du nouveau flux affiche les commandes de reprise/qualité, sans restauration automatique de l’ancien flux.
- Le choix de qualité est persisté après `STATE_READY`. Le changement préserve la pause, la vitesse et la position ; la restauration de piste est tentée par identifiant de flux. Les choix réellement proposés restent dépendants du flux renvoyé par Jellyfin.
- `SavedSessionStore` conserve des sessions complètes chiffrées via `TokenStore`/Keystore, indexées par empreinte de l’URL et du nom utilisateur. Les métadonnées publiques de `SavedServer` restent séparées. Aucun mot de passe n’est stocké.
- La bascule vérifie le compte sur le serveur cible avant d’activer la session, arrête la musique et reconstruit la navigation. La déconnexion retire l’accès du compte actif ; « oublier » retire l’accès mémorisé sans déconnecter la session actuellement utilisée.
- La recherche fédérée est implémentée ; l’agrégation de l’accueil et des bibliothèques reste à faire. Les lecteurs et files restent attachés à un seul compte actif.
