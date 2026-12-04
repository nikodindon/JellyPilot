# 🪼 JellyPilot

Client Android natif et indépendant pour regarder les films et séries de Jellyfin et écouter sa musique. Interface Jetpack Compose, français par défaut et anglais, sans publicité ni télémétrie.

[![CI](https://github.com/nikodindon/JellyPilot/actions/workflows/ci.yml/badge.svg?branch=dev)](https://github.com/nikodindon/JellyPilot/actions/workflows/ci.yml)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84)
![Licence](https://img.shields.io/badge/licence-MIT-blue)

**Statut : préversion en développement.** Serveur Jellyfin **10.11+** requis, testé sur 10.11.11. Le serveur peut fonctionner sur Linux, Windows, NAS ou Docker ; Linux Mint n’est pas obligatoire.

## Télécharger et installer

**[Télécharger les APK sur GitHub Releases](https://github.com/nikodindon/JellyPilot/releases)**

Ouvrir la préversion la plus récente et télécharger `JellyPilot-preview.apk` dans **Assets**, puis autoriser l’installation depuis le navigateur ou le gestionnaire de fichiers Android. Le fichier `SHA256SUMS.txt` permet de vérifier le téléchargement.

- Les APK actuels sont des **builds debug de préversion**, pas des versions de production auditées.
- Android n’accepte une mise à jour que si la signature est identique. Ne pas désinstaller une installation existante sans sauvegarde : cela efface sa configuration locale.
- Les builds CI sont aussi disponibles dans les **Artifacts** des [exécutions réussies](https://github.com/nikodindon/JellyPilot/actions/workflows/ci.yml) ; GitHub demande une connexion pour ces artifacts. Leur signature debug peut différer de celle des Releases.
- Aucun identifiant, serveur privé ou mot de passe n’est inclus dans les APK.

## Disponible aujourd’hui

| Domaine | Fonctionnalités implémentées |
|---|---|
| Connexion | Validation de l’URL, authentification classique et Quick Connect, restauration de session, configuration modifiable |
| Plusieurs serveurs | Accès chiffrés et bascule sans ressaisie ; accueil, sélecteur de bibliothèques et recherche sur les accès enregistrés ; **un seul compte actif pour parcourir une bibliothèque, les fiches et la lecture** |
| Catalogue | Accueil, bibliothèques paginées, fiches, saisons et épisodes ; artistes d’album → albums → morceaux dans la bibliothèque musicale active |
| Découverte | Recherche multi-serveurs avec origine des résultats, pagination indépendante, résultats partiels et retry par serveur ; filtres de type et historique effaçable par serveur/utilisateur |
| Filtres | Tri par ajout, nom, année ou note ; favoris et non-vus ; feuille avec appliquer/réinitialiser |
| Vidéo | Media3, lecture directe et repli HLS, reprise et progression Jellyfin, marquage vu, pistes audio, sous-titres texte externes, vitesse ; pause lorsque le lecteur n’est plus visible, hors PiP visible |
| Petite fenêtre vidéo | Bouton Picture-in-Picture sur les appareils compatibles Android 8+ ; passage via Accueil pendant la lecture, retour au plein écran sans redémarrage, commande lecture/pause Android |
| Téléchargements | Originaux de films, épisodes et morceaux avec pochette locale facultative ; ajout d’un album ou d’une saison en lot avec confirmation ; deux transferts simultanés maximum, annulation groupée, lecture locale et suppression |
| Qualité vidéo | Menu du lecteur : original/automatique, 1080p/8 Mb/s, 720p/4 Mb/s, 480p/1,5 Mb/s, 360p/750 kb/s, 240p/400 kb/s ; reprise à la position courante, choix mémorisé |
| Files vidéo | Épisode suivant dans la saison puis dans les saisons suivantes ; lecture aléatoire continue sans répétition, file persistée et modification des titres à venir |
| Musique | Lecture MP3 directe, file modifiable, aléatoire/répétition, mini-lecteur, arrière-plan et commandes système ; restauration locale de la file, de la position et de l’ordre aléatoire après arrêt du processus |
| Playlists Jellyfin | Création privée, ajout d’un morceau ou d’un album, parcours paginé, changement d’ordre, retrait d’une occurrence et suppression avec confirmation ; lecture dans l’ordre ou en aléatoire |
| Interface | Thèmes sombre/clair/système, couleur dynamique optionnelle, pochettes carrées, lecteur musical teinté par la pochette |

La lecture musicale aléatoire lancée depuis une bibliothèque construit sa file depuis **tous les morceaux de cette bibliothèque**, tous albums et artistes confondus, en respectant les filtres favoris/non-vus. Le premier morceau démarre sans attendre le catalogue complet ; les suivants sont ajoutés par pages sans interrompre la lecture. Pendant ce chargement, Suivant utilise les titres déjà ajoutés. Lancée depuis un album, la lecture reste limitée à cet album.

La file musicale est sauvegardée localement pour le serveur et le compte actifs. Elle revient **en pause** au redémarrage, sans lecture automatique. La position est enregistrée environ toutes les cinq secondes et lors des principales commandes. Si le processus est arrêté pendant le chargement du catalogue, seuls les titres déjà chargés sont restaurés. Un compteur indique le chargement en cours ; une interruption du catalogue laisse les titres disponibles et propose de réessayer.

Dans **Bibliothèque → Musiques → Artistes**, parcourir ou rechercher les artistes d’album, puis leurs albums. Les deux listes sont paginées et limitées à la bibliothèque du compte actif. Une fiche d’album conserve les commandes habituelles de lecture, d’aléatoire et de téléchargement. Ce parcours n’agrège pas encore les artistes de plusieurs serveurs.

Dans **Bibliothèque → Compte actif → Playlists musicales**, parcourir les playlists du compte actif ou créer une playlist privée. Depuis la fiche d’un **morceau ou album**, utiliser **Ajouter à une playlist**, choisir la destination puis confirmer ; Jellyfin développe les albums en morceaux et peut ignorer les titres déjà présents. Dans une playlist, **Monter / Descendre** modifie son ordre, **Retirer** cible uniquement l’occurrence choisie et **Supprimer la playlist** supprime la liste, jamais les fichiers musicaux. Les modifications sont enregistrées sur le serveur et dépendent des droits du compte. Après une erreur de modification, actualiser pour vérifier le résultat avant de réessayer.

La lecture d’une playlist charge toutes ses pages avant de démarrer et conserve son ordre et ses éventuels doublons, ou active l’aléatoire. Seuls les morceaux audio sont lus. Une file déjà lancée est une copie : modifier ou supprimer la playlist Jellyfin ne modifie pas cette file. Cette fonctionnalité ne télécharge pas la playlist pour une utilisation hors ligne.

Les profils vidéo limités demandent un **transcodage côté serveur**, audio compris. Leur disponibilité dépend des droits Jellyfin et des capacités du serveur. « Original/automatique » laisse Jellyfin négocier le flux ; ce n’est pas une mesure automatique du débit réseau.

## Limites et prochaines étapes

- **Accueil, sélecteur de bibliothèques et recherche multi-serveurs disponibles**. Dans Accueil, « Tous les serveurs » présente Reprendre, À suivre et Derniers ajouts séparément par compte, avec chargement, erreur et nouvelle tentative indépendants. Dans Bibliothèque, ce mode liste les bibliothèques par compte : choisir une bibliothèque distante demande confirmation et vérification de l’accès avant bascule, puis ouvre son catalogue paginé habituel avec filtres, artistes et lecture aléatoire. Il ne fusionne ni ne dédoublonne les médias de plusieurs bibliothèques dans une même grille. Le périmètre initial est le compte actif ; seuls les comptes dont l’accès chiffré est disponible sont interrogés. Les simples adresses mémorisées sans jeton nécessitent une reconnexion dans Profil.
- Chaque résultat conserve son serveur et son compte d’origine, même si deux serveurs utilisent le même identifiant de média. Ouvrir un résultat distant demande confirmation, vérifie l’accès puis change le compte actif et arrête la musique précédente. Un accès refusé ou indisponible ne bloque pas les autres résultats.
- Musique : pas encore de repli transcodé ni de remontée de progression musicale vers Jellyfin. La restauration de file est locale, pour le dernier compte actif, et ne constitue pas un téléchargement hors-ligne.
- L’enchaînement normal passe aux saisons suivantes et ignore les saisons vides. Une saison dont le chargement échoue n’est pas sautée silencieusement : une action Réessayer est proposée. Les spéciaux (saison 0) ne basculent pas automatiquement vers les saisons normales.
- Sous-titres : pas de garantie pour PGS/VobSub ou les styles ASS avancés.
- Playlists : pas encore de renommage, de gestion du partage, de recherche dédiée ni d’édition multi-serveurs. Les listes sont paginées avec « Charger la suite » ; pour déplacer un titre vers une page suivante, charger cette page d’abord. Les modifications simultanées depuis d’autres clients nécessitent une actualisation.
- Trickplay, Cast, widgets et mode **Pilote** (télécommande/administration) ne sont pas terminés.
- Le Picture-in-Picture dépend du support et de l’autorisation Android. Il masque les menus et le compte à rebours suivant : développer la fenêtre pour changer de qualité, consulter la file ou lancer l’épisode suivant. Quitter avec Accueil pendant une pause n’ouvre pas automatiquement une petite fenêtre.
- Un fichier absent du serveur peut produire une erreur HTTP 500 ; le lecteur permet de passer au titre suivant dans une file.
- La signature et la distribution d’une version de production stable restent à mettre en place.

## Télécharger pour lire hors ligne

1. Ouvrir la fiche d’un **film, épisode ou morceau**, puis **Télécharger l’original**. Le serveur doit autoriser les téléchargements pour ce compte.
2. Par défaut, le transfert attend un **réseau non facturé** selon Android (généralement le Wi-Fi). Décocher cette option autorise aussi les réseaux facturés : attention à la taille des vidéos originales.
3. Dans **Profil → Téléchargements**, consulter la progression, annuler, réessayer ou supprimer. **Lire hors ligne** apparaît seulement quand le fichier est complet et présent sur le téléphone.

Depuis un **album ou une saison**, utiliser **Télécharger l’album / la saison**. L’app prépare la liste complète paginée, annonce le nombre de fichiers et attend une confirmation. Les éléments déjà complets ou déjà pris en charge sont ignorés ; les fichiers manquants et les transferts échoués/annulés peuvent être ajoutés à nouveau. Le résumé indique combien ont été ajoutés et combien ont été ignorés.

Au maximum **deux transferts réseau** s’exécutent en parallèle. L’écran propose aussi d’annuler les transferts en attente ou en cours de la sélection du compte actif : les fichiers déjà disponibles et les demandes ajoutées ensuite restent inchangés. Les données partielles ne sont pas supprimées par une annulation ; utiliser **Supprimer du téléphone** pour récupérer leur espace.

Les fichiers restent dans le stockage privé de l’app et sont accessibles depuis le compte d’origine. La lecture locale ne demande pas le catalogue ni un flux au serveur ; sa position est enregistrée localement, sans synchroniser la progression ou le statut vu avec Jellyfin. Une suppression ne touche jamais au fichier du serveur. Supprimer un morceau local en cours de lecture arrête sa lecture avant d’effacer le fichier.

Une **pochette locale facultative** est récupérée après chaque nouveau téléchargement. Son absence ou son échec ne bloque pas la lecture du média. Elle apparaît dans Téléchargements, le lecteur musical, le mini-lecteur et la file musicale restaurée, sans revenir à une URL distante en mode hors ligne. Pour un fichier déjà téléchargé, **Conserver la pochette hors ligne** récupère uniquement l’image, selon la même contrainte de réseau non facturé que le média. Les anciens index sans URL d’image utilisent l’illustration principale du média ou de son album. Une image absente ou corrompue peut être redemandée. Chaque copie est limitée à **2 Mio**, en supplément de la taille du média affichée, et supprimée avec le téléchargement. Aucun fichier n’est réattribué à un autre compte, même si les noms d’utilisateur sont identiques.

**Limites :** originaux uniquement, pas de conversion de qualité, de téléchargement d’une série entière en une action ni de sous-titres externes téléchargés. Les pochettes sont des copies réduites ; il n’y a pas de galerie ni d’illustrations de fond hors ligne distinctes. La taille totale d’un lot n’est pas estimée avant transfert : une saison peut occuper plusieurs gigaoctets. Les pistes intégrées au fichier dépendent des codecs pris en charge par le téléphone. La reprise d’un transfert interrompu utilise un ETag fort et un Content-Range cohérent ; sinon le transfert repart de zéro. Les redirections ne sont pas suivies pour éviter de transmettre le jeton ailleurs.

Android peut différer les tâches selon le réseau, la batterie et ses quotas de fond. Les notifications peuvent être autorisées depuis l’écran des téléchargements ; elles ne sont pas imposées. Une réserve de 64 Mio est conservée lors des écritures. Désinstaller l’app supprime les fichiers locaux. Le hors-ligne nécessite une session déjà enregistrée : il ne permet pas de se connecter à un nouveau compte sans serveur.

## Sécurité et confidentialité

- Jetons et accès enregistrés chiffrés avec **AES-256-GCM et Android Keystore**. Aucun mot de passe conservé.
- Se déconnecter supprime l’accès mémorisé du compte actif ; oublier un serveur retire son accès local. Cela ne révoque pas les jetons sur le serveur Jellyfin.
- HTTPS recommandé. HTTP limité aux adresses privées/LAN/Tailscale avec avertissement. Pas de certificat accepté via « trust all ».
- Aucune télémétrie, aucun tracker, aucun service propriétaire obligatoire. Ne jamais publier de captures ou logs contenant des secrets.

## Développer

Prérequis : JDK 17, Android SDK 36 et ADB. Gradle utilise le wrapper du dépôt.

```bash
git clone https://github.com/nikodindon/JellyPilot.git
cd JellyPilot
git switch dev
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n fr.jellypilot.app/.MainActivity
```

Qualité et tests :

```bash
./gradlew ktlintCheck detekt lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest
scripts/test-device-ui.sh <adb-serial>
```

Sur un téléphone personnel, utiliser le script : il remplace les APK et lance directement l’instrumentation sans nettoyage Gradle UTP susceptible de désinstaller l’app. `assembleRelease` seul **ne produit pas un APK signé prêt à distribuer**.

### Stack et conventions

Kotlin 2.2.21 · Compose BOM 2025.10.01 · Media3 1.8.0 · Jellyfin SDK 1.8.0 · Hilt 2.57.2 · Room 2.7.2 · Coil 3.3.0 · Paging 3.3.6 · WorkManager 2.10.1 · AGP 8.13.2 · Gradle 8.13.

MVVM/UDF, coroutines/Flow, couches `core`, `data`, `domain`, `feature`. Préférences et files vidéo dans DataStore ; cache métadonnées Room. Le SDK Jellyfin 1.9.x nécessite une chaîne Kotlin plus récente et n’est pas adopté ici.

Principes à préserver : contenu immersif et commandes accessibles, cibles tactiles ≥48 dp, chaînes françaises et anglaises dans les ressources, états de chargement/erreur/vide explicites, aucune dépendance propriétaire obligatoire ni secret commité. Les captures sont des références revues manuellement, pas des tests pixel-perfect.

## Documentation

- [Architecture](docs/architecture.md) · [API Jellyfin et limites](docs/api-notes.md)
- [Environnement et tests sur appareil](docs/dev-environment.md)
- [Captures et références visuelles](docs/design/reference/)
- [Vision initiale archivée](docs/product-vision.md) : intentions de conception, **pas** fonctionnalités promises ou disponibles

Contributions bienvenues : tests, ktlint/detekt et captures pour les changements d’interface. Branche de développement : `dev`. Licence [MIT](LICENSE).

JellyPilot n’est pas affilié au projet Jellyfin.
