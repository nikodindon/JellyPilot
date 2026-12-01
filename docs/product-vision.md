# JellyPilot — vision initiale (archive)

> Document de conception historique, pas une liste des fonctionnalités disponibles.
> Pour le statut réel, les limites et les téléchargements, consulter le [README actuel](../README.md).

> Client Android moderne, fluide et ergonomique pour **piloter et regarder ton serveur Jellyfin** (hébergé sur Linux Mint), avec une vraie couche « télécommande / administration » en plus du simple lecteur.

![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-blue)
![Status](https://img.shields.io/badge/status-en%20d%C3%A9veloppement-orange)
[![CI](https://github.com/nikodindon/JellyPilot/actions/workflows/ci.yml/badge.svg?branch=dev)](https://github.com/nikodindon/JellyPilot/actions/workflows/ci.yml)

---

## Sommaire

1. [Vision](#1-vision)
2. [Fonctionnalités](#2-fonctionnalités)
3. [Design & ergonomie (UI/UX)](#3-design--ergonomie-uiux)
4. [Écrans & wireframes](#4-écrans--wireframes)
5. [Architecture technique](#5-architecture-technique)
6. [Structure du projet](#6-structure-du-projet)
7. [Intégration API Jellyfin](#7-intégration-api-jellyfin)
8. [Lecteur vidéo / audio](#8-lecteur-vidéo--audio)
9. [Stockage, cache, hors-ligne](#9-stockage-cache-hors-ligne)
10. [Sécurité & réseau](#10-sécurité--réseau)
11. [Performance, accessibilité, i18n](#11-performance-accessibilité-i18n)
12. [Tests & qualité](#12-tests--qualité)
13. [Environnement de dev](#13-environnement-de-dev)
14. [Build & lancement](#14-build--lancement)
15. [Roadmap](#15-roadmap)
16. [Contribuer / Licence](#16-contribuer--licence)

---

## 1. Vision

Les clients Jellyfin existants sont soit officiels mais austères, soit tiers mais limités. **JellyPilot** vise :

- une **interface soignée** (Material 3, immersive, orientée affiches/backdrops) et **utilisable à une main** ;
- un **lecteur robuste** (direct play prioritaire, transcodage en repli, sous-titres, pistes audio, reprise de lecture) ;
- un mode **« Pilote »** : télécommander les autres lecteurs Jellyfin, lancer un scan de bibliothèque, surveiller l'activité et l'état du serveur depuis le téléphone ;
- une app **100 % native Kotlin**, rapide, sans dépendance propriétaire (pas de Google Play Services obligatoires, Chromecast en option).

**Cible serveur** : Jellyfin 10.9+ (testé sur 10.10/10.11) installé sur Linux Mint (bare metal, VM ou Docker).
**Cible Android** : minSdk 26 (Android 8.0), targetSdk = dernière version stable.

## 2. Fonctionnalités

### 2.1 MVP (v0.1 – v0.3)

| Domaine | Détail |
|---|---|
| **Connexion** | Saisie URL serveur (http/https, port, sous-chemin), découverte automatique sur le LAN, validation `/System/Info/Public`, connexion login/mot de passe, **Quick Connect**, multi-comptes et multi-serveurs, jeton stocké chiffré |
| **Accueil** | Rangées : *Reprendre*, *À suivre* (Next Up), *Derniers ajouts* par bibliothèque, *Recommandations*, *Favoris* ; hero banner en haut avec backdrop |
| **Bibliothèques** | Films, Séries, Musique, Livres audio, Photos, Collections, Playlists ; grilles adaptatives |
| **Navigation catalogue** | Tri (nom, date d'ajout, note, année, durée), filtres (genre, année, non-vus, favoris, résolution, HDR), index alphabétique rapide |
| **Fiche détail** | Backdrop, affiche, synopsis, note communautaire/critique, casting (clic → filmographie), genres, studios, similaires, bouton Lecture/Reprendre/Bande-annonce, marquer vu/favori, choix version (si plusieurs fichiers), pistes audio/sous-titres |
| **Séries** | Saisons, épisodes avec miniatures, progression, prochain épisode |
| **Recherche** | Recherche instantanée (debounce), suggestions, résultats groupés par type, historique |
| **Lecteur** | Voir §8 |
| **Paramètres** | Thème, langue, qualité streaming, sous-titres, gestes, cache, comptes |

### 2.2 Phase 2 (v0.4 – v0.6)

- **Téléchargements hors-ligne** (films/épisodes/musique) avec file d'attente, Wi-Fi only, progression, reprise.
- **Lecteur musical** complet : service en arrière-plan, notification média, écran verrouillé, file de lecture, paroles (si dispo), égaliseur système.
- **Picture-in-Picture**, lecture en arrière-plan audio.
- **Chromecast** (Cast SDK, optionnel via flavor `withCast`).
- **Trickplay** (miniatures de timeline au scrubbing).
- **Segments média** (skip intro / skip générique si plugin Intro Skipper présent).
- **Widgets** Android (Reprendre la lecture).

### 2.3 Phase 3 — Mode « Pilote » (v0.7+)

- **Télécommande** : liste des sessions actives (`/Sessions`) ; play/pause/seek/volume/stop, envoyer un média vers un autre appareil (TV, navigateur…), envoyer un message à l'écran.
- **Cast vers un client Jellyfin** (SyncPlay / lecture à distance).
- **Dashboard serveur** : version, OS, utilisateurs connectés, flux en cours (direct play vs transcodage, bitrate, codec), espace disque des bibliothèques, activité récente, journaux.
- **Actions admin** : scan de bibliothèque (global/par bibliothèque), rafraîchir métadonnées d'un média, tâches planifiées (lister/lancer/arrêter), redémarrer/arrêter le serveur (avec confirmation + droits admin).
- **Wake-on-LAN** : réveiller le serveur Linux Mint (MAC + broadcast configurables).
- **Notifications** locales : fin de scan, nouveau contenu ajouté (polling WorkManager / WebSocket quand l'app est ouverte).
- **Gestion utilisateurs** (lecture seule puis édition basique).

### 2.4 Hors périmètre (pour l'instant)

Android TV / Fire TV (prévu en phase 4 avec module dédié), iOS, support des plugins tiers autres que Intro Skipper, Live TV/DVR (étude ultérieure).

## 3. Design & ergonomie (UI/UX)

### 3.1 Principes

1. **Pouce d'abord** : actions principales en bas de l'écran, navigation par barre inférieure, aucune action critique tout en haut.
2. **Contenu immersif** : les visuels (backdrops, affiches) dominent ; chrome minimal ; palette dynamique extraite de l'affiche (Palette API) sur la fiche détail.
3. **Zéro friction** : reprise de lecture en 1 tap depuis l'accueil, mémorisation des choix audio/sous-titres, gestes dans le lecteur.
4. **Feedback permanent** : skeletons/shimmer au chargement, états vides illustrés, erreurs actionnables (« Réessayer », « Vérifier l'URL »), snackbars annulables.
5. **Cohérence Material 3** (Material You) avec identité propre.

### 3.2 Charte visuelle

- **Thème sombre par défaut** (OLED : fond `#0B0B10` pur), thème clair et *Material You dynamique* optionnels.
- **Couleur primaire** : violet/bleu Jellyfin (`#7B5CFA` → `#00A4DC` en dégradé d'accent) ; surfaces `#14141C` / `#1C1C26`.
- **Typographie** : Inter (ou Roboto Flex) ; titres en semi-bold, métadonnées en `onSurfaceVariant`.
- **Formes** : coins arrondis 12–16 dp, affiches 2:3, vignettes 16:9, avatars ronds.
- **Animations** : transitions partagées affiche → fiche détail (shared element), fondu enchaîné des backdrops, ressorts légers sur les boutons, parallaxe discrète du hero. Respect de « réduire les animations ».
- **Iconographie** : Material Symbols (rounded).

### 3.3 Navigation

Barre inférieure à 5 destinations : **Accueil · Bibliothèque · Recherche · Pilote · Profil**.
Adaptatif : `NavigationRail` sur tablette / mode paysage large, grilles `Adaptive`, layouts *list-detail* sur grands écrans (Window Size Classes).

### 3.4 Lecteur — gestes & commandes

- Double-tap gauche/droite : −10 s / +30 s (configurable), avec ripple et compteur cumulé.
- Glisser vertical côté gauche : luminosité ; côté droit : volume.
- Glisser horizontal : seek avec aperçu trickplay.
- Pincer : zoom/ajustement (fit / fill / 16:9 / 4:3).
- Appui long : vitesse x2 temporaire.
- Verrouillage des contrôles, rotation auto/verrouillée, mode Cinéma (barre système masquée).
- Menu rapide : audio, sous-titres (+ décalage, taille, style), qualité/bitrate, vitesse, minuteur de veille, infos techniques (« Stats pour les nerds »).

## 4. Écrans & wireframes

```
┌───────────────────────────┐   ┌───────────────────────────┐
│  ▓▓▓▓▓ HERO BACKDROP ▓▓▓▓ │   │ ◀        [♡] [⋮]          │
│  ▓ Titre du film       ▓▓ │   │ ▓▓▓▓▓▓ BACKDROP ▓▓▓▓▓▓▓▓▓ │
│  ▓ 2024 · 2h12 · ★ 8.1 ▓▓ │   │  ┌────┐ Titre              │
│  ▓ [▶ Reprendre] [＋]  ▓▓ │   │  │affi│ 2024 · 2h12 · 16+  │
│                           │   │  │che │ ★ 8.1  🍅 92%       │
│ Reprendre            ›    │   │  └────┘                    │
│ [▭][▭][▭][▭] →            │   │ [  ▶ Lecture  ] [⬇] [✓]   │
│ À suivre             ›    │   │ Synopsis…           (plus) │
│ [▭][▭][▭][▭] →            │   │ Audio: FR 5.1 ▾  ST: FR ▾  │
│ Derniers films       ›    │   │ Casting  (○)(○)(○)(○) →    │
│ [▯][▯][▯][▯] →            │   │ Similaires [▯][▯][▯] →     │
├───────────────────────────┤   ├───────────────────────────┤
│ 🏠   📚   🔍   🎛   👤    │   │ 🏠   📚   🔍   🎛   👤    │
└───────────────────────────┘   └───────────────────────────┘
        ACCUEIL                         FICHE DÉTAIL
```

| Écran | Contenu clé |
|---|---|
| **Splash / Onboarding** | Logo animé, 3 slides (bienvenue, connexion, astuces) au premier lancement |
| **Ajout serveur** | Champ URL avec auto-complétion (`http://`, port 8096), serveurs découverts sur le LAN, test de connexion en direct, aide si échec |
| **Login** | Liste des utilisateurs publics (avatars) ou saisie manuelle, Quick Connect (code à 6 chiffres), « rester connecté » |
| **Accueil** | Hero carrousel + rangées horizontales, pull-to-refresh |
| **Bibliothèque** | Onglets par bibliothèque, grille/liste, filtres via bottom sheet, index A-Z |
| **Détail film / série / épisode / artiste / album** | Voir wireframe ci-dessus ; palette dynamique |
| **Recherche** | Barre persistante, chips de type, résultats progressifs |
| **Lecteur vidéo** | Plein écran, overlay auto-masqué, scrubber + trickplay, skip intro |
| **Lecteur audio** | Pochette plein écran, mini-player persistant au-dessus de la barre de navigation, file de lecture |
| **Pilote** | Sessions actives (cartes avec miniature + contrôles), Dashboard, Tâches, Scan, WoL |
| **Téléchargements** | Liste, progression, espace utilisé, suppression par lot |
| **Profil / Paramètres** | Comptes, apparence, lecture, réseau, stockage, à propos, journaux de debug |

## 5. Architecture technique

### 5.1 Stack

| Couche | Choix |
|---|---|
| Langage | **Kotlin** (coroutines + Flow) |
| UI | **Jetpack Compose** + Material 3, Compose Navigation (type-safe), Window Size Classes |
| Architecture | **MVVM + UDF** (UiState / UiEvent / UiEffect), Clean Architecture légère (data / domain / ui) |
| DI | **Hilt** |
| API Jellyfin | **Jellyfin Kotlin SDK** (`org.jellyfin.sdk:jellyfin-core`), repli possible sur Retrofit/OkHttp pour endpoints non couverts |
| Réseau | OkHttp (intercepteurs : auth, logs, retry), WebSocket pour `/socket` |
| Lecture | **AndroidX Media3** (ExoPlayer, MediaSession, UI) + extensions FFmpeg optionnelles |
| Images | **Coil 3** (+ BlurHash placeholders) |
| Persistance | **Room** (cache catalogue, téléchargements), **DataStore** (préférences), `EncryptedSharedPreferences`/Keystore (tokens) |
| Tâches de fond | **WorkManager** (téléchargements, sync, notifications) |
| Pagination | **Paging 3** (+ RemoteMediator pour cache) |
| Tests | JUnit5, MockK, Turbine, Compose UI Test, Paparazzi/Roborazzi (screenshots) |
| Qualité | ktlint + detekt, Gradle Version Catalog (`libs.versions.toml`), GitHub Actions CI |
| Build | Gradle KTS, AGP récent, R8 en release |

### 5.2 Flux de données

```
Compose UI ──events──▶ ViewModel ──▶ UseCase ──▶ Repository ──▶ [Remote: Jellyfin SDK] 
     ▲                     │                          │            [Local : Room / DataStore]
     └──── UiState (StateFlow) ◀──────────────────────┘
```

- Source de vérité : **Room** pour le catalogue consulté (cache-first, stale-while-revalidate) ; API pour la fraîcheur ; état de lecture synchronisé avec le serveur (`/Sessions/Playing*`).
- Gestion d'erreurs : `sealed interface AppResult<T>` (Success / Error(type, cause)) ; mapping vers messages utilisateur localisés.

## 6. Structure du projet

Module unique au départ (`app`), découpé par **packages** pour permettre une modularisation Gradle ultérieure sans réécriture.

```
jellypilot/
├── README.md
├── LICENSE
├── .github/
│   └── workflows/ci.yml                # build + lint + tests
├── gradle/
│   └── libs.versions.toml              # version catalog
├── build.gradle.kts
├── settings.gradle.kts
├── docs/
│   ├── architecture.md
│   ├── api-notes.md                    # endpoints utilisés, quirks
│   ├── design/                         # captures, maquettes, palette
│   └── dev-environment.md              # infos serveur de test / ADB
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── res/                    # strings (fr, en), icônes, thèmes, xml/network_security_config
        │   └── kotlin/fr/jellypilot/app/
        │       ├── JellyPilotApp.kt            # @HiltAndroidApp
        │       ├── MainActivity.kt             # single activity, NavHost
        │       │
        │       ├── core/
        │       │   ├── common/                 # AppResult, dispatchers, extensions, logger
        │       │   ├── designsystem/           # Theme, Color, Typography, Shapes, composants (PosterCard, HeroBanner, ShimmerBox, EmptyState, ErrorState…)
        │       │   ├── navigation/             # routes type-safe, NavHost, BottomBar/Rail
        │       │   ├── network/                # JellyfinClientFactory, intercepteurs, NetworkMonitor, ServerDiscovery (UDP 7359)
        │       │   ├── datastore/              # préférences utilisateur
        │       │   ├── database/               # Room: AppDatabase, DAOs, entités, converters
        │       │   ├── security/               # TokenStore (Keystore), cert pinning/trust store
        │       │   └── util/                   # formatters (durée, taille), BlurHash, WakeOnLan
        │       │
        │       ├── data/
        │       │   ├── model/                  # DTO ↔ domaine ↔ entités (mappers)
        │       │   ├── repository/             # AuthRepository, ServerRepository, LibraryRepository, ItemRepository, PlaybackRepository, SearchRepository, SessionRepository, AdminRepository, DownloadRepository
        │       │   ├── paging/                 # PagingSources / RemoteMediators
        │       │   └── websocket/              # JellyfinSocket (messages Sessions, LibraryChanged, ScheduledTasks…)
        │       │
        │       ├── domain/
        │       │   ├── model/                  # MediaItem, Movie, Series, Episode, Album, Track, Person, Session, ServerInfo…
        │       │   └── usecase/                # GetHomeRows, GetItemDetail, StartPlayback, ReportProgress, ToggleFavorite, TriggerLibraryScan…
        │       │
        │       ├── player/
        │       │   ├── PlaybackService.kt      # MediaSessionService (Media3)
        │       │   ├── PlayerManager.kt        # construction ExoPlayer, track selection, DataSource
        │       │   ├── StreamUrlBuilder.kt     # direct play vs transcodage (DeviceProfile)
        │       │   ├── DeviceProfileFactory.kt # capacités codecs de l'appareil
        │       │   ├── ProgressReporter.kt     # /Sessions/Playing, Progress, Stopped
        │       │   └── cast/                   # Chromecast (flavor withCast)
        │       │
        │       ├── download/                   # DownloadWorker, DownloadManager, notifications
        │       │
        │       └── feature/
        │           ├── onboarding/             # OnboardingScreen/VM
        │           ├── server/                 # AddServer, discovery
        │           ├── auth/                   # Login, QuickConnect, UserPicker
        │           ├── home/                   # HomeScreen, HomeViewModel, HeroCarousel
        │           ├── library/                # LibraryScreen, filtres, tri, A-Z
        │           ├── detail/                 # Movie/Series/Season/Episode/Album/Artist/Person
        │           ├── search/
        │           ├── player/                 # PlayerScreen, overlay, gestes, menus audio/ST
        │           ├── music/                  # NowPlaying, MiniPlayer, Queue
        │           ├── pilot/                  # Sessions, RemoteControl, Dashboard, Tasks, WoL
        │           ├── downloads/
        │           └── settings/               # Apparence, lecture, réseau, stockage, à propos
        │
        ├── test/                       # tests unitaires (VM, usecases, mappers)
        ├── androidTest/                # tests instrumentés / Compose UI
        └── debug/                      # outils debug (overlay logs réseau)
```

**Convention par feature** : `XxxScreen.kt` (composable stateless) · `XxxViewModel.kt` · `XxxUiState.kt` (state/event/effect) · `components/` · `navigation/XxxNavigation.kt`.

## 7. Intégration API Jellyfin

Endpoints principaux (liste non exhaustive, à maintenir dans `docs/api-notes.md`) :

| Besoin | Endpoint |
|---|---|
| Infos publiques / validation serveur | `GET /System/Info/Public` |
| Auth | `POST /Users/AuthenticateByName`, Quick Connect : `/QuickConnect/Initiate`, `/Connect`, `/Users/AuthenticateWithQuickConnect` |
| Bibliothèques | `GET /UserViews` |
| Items (catalogue, recherche, filtres) | `GET /Items`, `/Items/{id}`, `/Items/Latest`, `/Items/Resume`, `/Shows/NextUp`, `/Shows/{id}/Episodes`, `/Search/Hints` |
| Images | `GET /Items/{id}/Images/{type}` (+ tag, maxWidth, BlurHash) |
| Lecture | `POST /Items/{id}/PlaybackInfo`, `GET /Videos/{id}/stream` / `master.m3u8`, `/Audio/{id}/universal` |
| Rapport de lecture | `POST /Sessions/Playing`, `/Sessions/Playing/Progress`, `/Sessions/Playing/Stopped` |
| Vu / favori | `POST/DELETE /UserPlayedItems/{id}`, `/UserFavoriteItems/{id}` |
| Sessions & télécommande | `GET /Sessions`, `POST /Sessions/{id}/Playing`, `/Sessions/{id}/Playing/{cmd}`, `/Sessions/{id}/Message` |
| Admin | `POST /Library/Refresh`, `GET/POST /ScheduledTasks`, `GET /System/Info`, `/System/ActivityLog/Entries`, `POST /System/Restart` |
| Temps réel | WebSocket `/socket?api_key=…&deviceId=…` |

**En-tête d'auth** : `Authorization: MediaBrowser Client="JellyPilot", Device="<modèle>", DeviceId="<uuid persistant>", Version="<x.y.z>", Token="<token>"`.

Règles : toujours paginer (`startIndex`/`limit`), ne demander que les `fields` utiles, gérer reverse-proxy avec sous-chemin (`/jellyfin`), tolérer les versions serveur différentes.

## 8. Lecteur vidéo / audio

- **Priorité Direct Play** : un `DeviceProfile` généré selon les codecs réellement supportés (MediaCodecList : H.264/HEVC/AV1/VP9, AAC/AC3/EAC3/DTS/Opus/FLAC…).
- **Direct Stream** (remux) puis **Transcodage HLS** si nécessaire ; bitrate max configurable (Auto / 120 / 40 / 20 / 8 / 4 Mbps…), adaptation au réseau (Wi-Fi vs mobile).
- **Sous-titres** : SRT/ASS/SSA/PGS/VobSub (incrustation serveur si non supporté), préférences de langue, décalage temps réel, style personnalisable.
- **Pistes audio** : sélection, préférence de langue, mixage stéréo si nécessaire.
- **HDR / Dolby Vision** : passthrough si l'écran le supporte, sinon tone-mapping serveur.
- **Reprise** : position synchronisée avec le serveur, reprise au point exact, marquage « vu » à ~90 %.
- **Session média** : notification, commandes Bluetooth/casque, Android Auto (phase ultérieure pour l'audio), audio focus.
- **Épisodes suivants** : lecture continue avec compte à rebours annulable.
- **Robustesse** : reconnexion après perte réseau, retry avec backoff, messages d'erreur clairs (codec non supporté, serveur injoignable).

## 9. Stockage, cache, hors-ligne

- Cache Room des métadonnées (TTL configurable), cache disque Coil (images, 512 Mo par défaut).
- Téléchargements : fichier original ou transcodé (qualité choisie), stockage app-specific (`getExternalFilesDir`), index Room, lecture hors-ligne via `CacheDataSource`/fichier local, suppression auto des vus (option).
- Gestion de l'espace : indicateur, limite configurable, purge manuelle.

## 10. Sécurité & réseau

- Jetons chiffrés (Android Keystore) ; jamais de mot de passe stocké.
- **HTTPS recommandé** ; HTTP en clair autorisé uniquement pour LAN/IP privées via `network_security_config` (avertissement affiché).
- Support des certificats auto-signés via **épinglage explicite** (l'utilisateur valide l'empreinte, jamais de « trust all »).
- Pas de télémétrie, pas de tracker. Logs de debug masquant tokens/URLs sensibles.
- Accès distant conseillé : reverse proxy (Caddy/Nginx) + HTTPS, ou VPN (WireGuard/Tailscale).
- Actions admin protégées : confirmation, vérification du rôle administrateur.

## 11. Performance, accessibilité, i18n

- Démarrage < 1,5 s à froid ; scroll 60 fps minimum ; `LazyColumn/LazyGrid` avec `key`, Baseline Profiles + Macrobenchmark.
- Images dimensionnées à la taille d'affichage, BlurHash en placeholder.
- Accessibilité : TalkBack (contentDescription), contrastes AA, cibles tactiles ≥ 48 dp, police agrandie, navigation clavier/D-pad.
- Langues : **français** (référence) et **anglais** ; toutes les chaînes dans `strings.xml`.

## 12. Tests & qualité

- Unitaires : ViewModels, use cases, mappers, `StreamUrlBuilder`/`DeviceProfileFactory`.
- UI : tests Compose sur parcours critiques (login → accueil → lecture).
- Intégration : tests contre un **serveur Jellyfin de test** (docker ou instance dédiée) ou MockWebServer.
- CI GitHub Actions : `./gradlew ktlintCheck detekt testDebugUnitTest assembleDebug` sur chaque PR.
- Références visuelles et checklist de revue : [`docs/design/reference/`](docs/design/reference/).
- Tests UI sur téléphone sans désinstaller l’app : `scripts/test-device-ui.sh <adb-serial>`.
- Conventional Commits, branches `main` (stable) / `dev`.

## 13. Environnement de dev

- **Serveur** : Jellyfin sur Linux Mint (accessible en LAN ; infos exactes — IP, port, utilisateur de test — à renseigner dans `docs/dev-environment.md`, **sans secrets commités**).
- **Appareil de test** : téléphone Android physique connecté en **USB avec le débogage activé** (ADB). Vérification : `adb devices`.
- **Outils** : JDK 17+, Android SDK (platform-tools, build-tools), Gradle wrapper, Android Studio facultatif (le projet doit se builder en ligne de commande).
- **Agent de dev** : développement assisté par un agent **OpenCode** pouvant builder, installer (`adb install`), lancer, lire `adb logcat` et prendre des captures (`adb exec-out screencap -p`).
- Secrets en local : `local.properties` / `.env` ignorés par git.

## 14. Build & lancement

```bash
# cloner
git clone https://github.com/<ton-user>/jellypilot.git && cd jellypilot

# vérifier l'appareil
adb devices

# compiler + installer en debug
./gradlew installDebug

# lancer l'app
adb shell am start -n fr.jellypilot.app/.MainActivity

# logs filtrés
adb logcat --pid=$(adb shell pidof -s fr.jellypilot.app)

# tests & lint
./gradlew testDebugUnitTest ktlintCheck detekt

# APK release signé
./gradlew assembleRelease
```

## 15. Roadmap

- [x] **v0.1** — Squelette, design system, connexion serveur + login, accueil, bibliothèques, fiche détail
- [x] **v0.2** — Lecteur vidéo (direct play + transcodage de repli), sous-titres/audio, reprise, rapport de lecture
- [ ] **v0.3** — Recherche, filtres/tri, séries complètes, favoris/vu, paramètres, onboarding
  - Déjà disponibles : recherche paginée (films, séries, albums, morceaux), filtres par type, tri du catalogue
    (date, nom, année, note), favoris/non-vus, navigation saisons/épisodes et favoris/vu sur les fiches.
  - Connexion serveur/identifiants éditables avec validation ; épisode suivant dans la même saison avec compte à
    rebours annulable. Historique de recherche effaçable et serveurs enregistrés (adresse/identifiant, reconnexion
    requise) disponibles. Filtres avancés et bascule multi-comptes sans ressaisie restent à compléter.
  - « Lire au hasard » dans les bibliothèques, séries, saisons et albums : sélection côté serveur parmi les films,
    épisodes ou morceaux, y compris hors des pages chargées ; filtres favoris/non-vus respectés en bibliothèque.
  - Vidéo aléatoire : file continue mélangée une fois, sans répétition avant sa fin, avec compteur, bouton suivant
    et compte à rebours annulable. La file conserve le périmètre et les filtres choisis au lancement.
- [ ] **v0.4** — Musique + lecteur audio en arrière-plan, PiP, trickplay
  - Lecture MP3 directe, file d’album, mini-lecteur, arrière-plan/notification, aléatoire et répétition disponibles.
    PiP, trickplay et les fonctions musicales avancées restent à compléter.
- [ ] **v0.5** — Téléchargements hors-ligne
- [ ] **v0.6** — Chromecast, skip intro, widgets, Material You dynamique
- [ ] **v0.7** — Mode Pilote : sessions & télécommande, dashboard
- [ ] **v0.8** — Actions admin (scan, tâches), Wake-on-LAN, notifications
- [ ] **v1.0** — Stabilisation, accessibilité, perfs (baseline profiles), publication APK (GitHub Releases) / F-Droid
- [ ] **v1.x** — Android TV, Android Auto, tablettes optimisées

## 16. Contribuer / Licence

Les issues et PR sont bienvenues : forker, créer une branche `feature/ma-feature`, respecter ktlint/detekt, ajouter des tests, ouvrir une PR décrivant le changement (captures d'écran pour l'UI).

Distribué sous licence **MIT** (voir `LICENSE`).

> JellyPilot est un projet indépendant, non affilié au projet Jellyfin. « Jellyfin » est une marque de ses propriétaires respectifs.
