# Références visuelles

Captures de JellyPilot sur **Realme RMX3834**, Android 15/API 35, écran 720×1600, densité 320 dpi,
français, thème sombre, taille de police standard. Les barres système sont recadrées : images **720×1440**.
Les pochettes et illustrations proviennent de la bibliothèque de test et restent la propriété de leurs ayants droit ;
elles ne sont pas distribuées comme ressources de l’application. Aucun écran de compte ni identifiant de connexion
n’est inclus.

| Écran | Référence | Points à vérifier |
|---|---|---|
| Bibliothèque musicale | [library-music.png](library-music.png) | Pochettes carrées, titres longs tronqués, barre compacte, pas de faux total |
| Tri et filtres | [library-filters.png](library-filters.png) | Tri unique, filtres combinables, boutons Réinitialiser/Appliquer accessibles |
| Album | [album-tracks.png](album-tracks.png) | Numéros de piste et durées, lecture indépendante de l’ouverture de la fiche |
| Saison | [season-episodes.png](season-episodes.png) | Miniature, numéro d’épisode, synopsis court et progression |
| Lecteur musical | [music-player.png](music-player.png) | Pochette, hiérarchie titre/artiste/album, seek et commandes tactiles |
| Mini-lecteur | [music-mini-player.png](music-mini-player.png) | Pochette, artiste, progression, pause et suivant au-dessus de la navigation |
| File musicale | [music-queue.png](music-queue.png) | Morceau courant surligné, menu pour déplacer/retirer, arrêt accessible |
| File vidéo | [video-queue.png](video-queue.png) | Titres à venir modifiables ; titre courant et historique protégés |
| Qualité vidéo | [video-quality.png](video-quality.png) | Profils résolution/débit, sélection radio, explication du transcodage et défilement sur petit écran |
| Reprise musicale | [music-restored-queue.png](music-restored-queue.png) | File de 4 082 titres restaurée après arrêt forcé, position/durée visibles et lecture en pause ; illustration de remplacement si aucune pochette |
| Petite fenêtre vidéo | [video-pip.png](video-pip.png) | Surface vidéo seule, sans menus ni contrôles plein écran ; capture limitée à la fenêtre PiP, 394×222, sans arrière-plan du téléphone |
| Téléchargements | [downloads.png](downloads.png) | Original complet, taille et lecture locale explicites, suppression locale et notifications optionnelles ; aucun identifiant de compte affiché |
| Pochette téléchargée | [downloads-artwork.png](downloads-artwork.png) | Image locale et disponibilité hors ligne explicites ; aucun repli sur le réseau pour afficher l’image |
| Musique hors ligne restaurée | [music-offline-artwork.png](music-offline-artwork.png) | Pochette locale, libellé Hors ligne, position et pause conservées après fermeture forcée ; couleurs issues de la pochette |
| Téléchargement d’un album | [download-album-confirm.png](download-album-confirm.png) | Nombre de fichiers avant confirmation, avertissement sur les originaux, réseau non facturé par défaut, annulation sans démarrer de transfert |

## Vérification

Ces images servent à la **revue manuelle**, pas à une comparaison pixel par pixel automatisée : position de lecture,
contenu du serveur et file aléatoire peuvent varier. Pour une modification d’interface, comparer surtout dimensions,
alignements, lisibilité, contrastes et absence de chevauchement. Vérifier également le thème clair, les contenus sans
image, les titres longs et une grande police. Les tests instrumentés vérifient notamment les filtres à 150 % de police.

```bash
./gradlew ktlintCheck detekt lintDebug testDebugUnitTest assembleDebug
scripts/test-device-ui.sh <adb-serial>
```

Prendre les captures uniquement lorsque JellyPilot est au premier plan, sans formulaire de connexion ouvert.
Une capture ADB brute peut être recadrée de 64 pixels en haut et 96 en bas pour ce téléphone. Ne pas remplacer les
références sans vérifier visuellement les nouvelles images. Les tests sur appareil utilisent l’installation de
remplacement pour préserver les préférences et la session, plutôt que le nettoyage UTP de Gradle.
