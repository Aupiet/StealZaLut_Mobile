# StealZaLUT Mobile

[![Release: v1.0.0-beta.2](https://img.shields.io/badge/Release-v1.0.0--beta.2-F5B301?style=flat)](https://github.com/Aupiet/StealZaLut_Mobile/releases)
[![Android API 24+](https://img.shields.io/badge/Android-API%2024%2B%20(Nougat%20%E2%86%92%2015)-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20(Material%203)-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Engine: 100% Kotlin JVM](https://img.shields.io/badge/Engine-100%25%20Kotlin%20JVM%20Pur-7F52FF?logo=kotlin&logoColor=white)](engine/)
[![APK Size: ~4.4 MB](https://img.shields.io/badge/APK-~4.4%20MB%20(No%20Chaquopy)-success.svg)](app/build/outputs/apk/release/)
[![Golden Master: 44 tests bit-exact](https://img.shields.io/badge/Golden%20Master-44%20cas%20(Bit--Exact)-brightgreen.svg)](engine/src/test/)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Architecture: ARCHITECTURE.md](https://img.shields.io/badge/Doc-ARCHITECTURE.md-blue.svg)](ARCHITECTURE.md)
[![Audit & Avancement](https://img.shields.io/badge/Audit-AUDIT__ET__AVANCEMENT.md-informational.svg)](docs/AUDIT_ET_AVANCEMENT.md)

> **Application mobile Android 100% hors-ligne d'étalonnage cinématographique et d'édition photo studio, avec pipeline non-destructif en 3 étapes, Auto-Edit intelligent, gestionnaire de presets (`.szlpreset`) et export Adobe 3D LUT (`.cube`) de qualité professionnelle.**

---

## 1. Présentation du Projet & Parité Desktop

**StealZaLUT Mobile** est l'équivalent mobile complet de la version de référence desktop [**StealZaLUT Desktop**](https://github.com/whoismathieu/stealzalut.git). L'application transpose la puissance colorimétrique professionnelle des stations de travail de post-production cinématographique directement dans le creux de la main, sur smartphone et tablette Android.

### Parité Visuelle à 100% avec StealZaLUT Desktop
Sur Mobile comme sur Desktop, l'algorithme garantit un transfert colorimétrique dynamique et éclatant :
- **Dynamique nocturne et urbaine préservée** : Les ambiances riches (ex: ciel cyan/émeraude de nuit) et les petits détails très saturés (néons rouges et jaunes, balises d'immeubles, éclairages urbains) sont fidèlement capturés grâce à un échantillonnage haute fidélité ($512\text{ px}$ en interpolation `LANCZOS`) et à l'élimination des compressions destructrices.
- **Rendu initial pur à 100%** : Toutes les protections du filtre (verrouillage de luminance, protection de l'axe neutre, roll-off des extrêmes) sont fixées à `0.0` par défaut afin de délivrer immédiatement à l'application d'un style l'effet cinématographique pur de l'image de référence. L'utilisateur affine ensuite précisément son rendu à l'aide des curseurs de réglage.
- **Principe WYSIWYG Universel** : Ce que vous voyez sur l'écran OLED 120 Hz de votre smartphone correspond au pixel près à ce qui est encodé dans le fichier exporté ou injecté dans votre timeline vidéo desktop.

---

## 2. Fonctionnalités Majeures

### 2.1 Pipeline Non-Destructif en 3 Étapes

Le cœur du traitement repose sur un pipeline vectorisé modulaire :

```mermaid
graph LR
    subgraph Etape1 ["Étape 1 : Pure Filter"]
        PF["Transfert Colorimétrique Pur\n(HM-MKL-HM, MVGD, Reinhard, HM)\nou LUT 3D importée"]
    end

    subgraph Etape2 ["Étape 2 : Retravail du Filtre"]
        RF["Affinement Ciblé (OKLab)\n• Intensité (0-100%)\n• Luma Lock (Lumière source)\n• Extremes Roll-off\n• Neutral Axis Lock\n• Skin Tone Lock\n• Lissage Spatial 3D"]
    end

    subgraph Etape3 ["Étape 3 : Post-Grading"]
        PG["Laboratoire Studio\n• Exposition (EV), Contraste, Ombres, Hautes Lumières\n• Température, Teinte, Vibrance, Saturation\n• Clarté, Netteté, Grain argentique"]
    end

    Etape1 --> Etape2 --> Etape3
```

1. **Étape 1 : Pure Filter**
   - Implémente les algorithmes de transfert optimal 100 % Kotlin dans `:engine` : `hm-mkl-hm`, `mkl`, `hm`, `reinhard` (CIE $L^*a^*b^*$ D65), `oklab`, `ambiance`, `look` (courbe tonale + transport optimal 3D en Oklab), et `zones` (segmentation K-means et correspondances interactives avec réaffectation manuelle WYSIWYG).
   - Construit une table de correspondance 3D unifiée dans l'espace cible choisi (`sRGB`, `Display P3`, `Adobe RGB`, `Rec.709`) avec préservation des couleurs vives (`preserveVivid`) et export Lightroom `.xmp` / JSON.
2. **Étape 2 : Retravail du Filtre (Calibration)**
   - **Intensité globale** : Interpolation linéaire fluide entre l'image originale et le filtre pur.
   - **Luma Lock**, **Preserve Vivid Colors**, **Extremes Roll-off**, **Neutral Axis Lock**, **Skin Tone Lock** et **Lissage Spatial 3D** en espace perceptuel OKLab.
3. **Étape 3 : Post-Grading & Effets Studio**
   - **Lumière** : Exposition calibrée en EV ($2^{EV}$ en espace linéaire), Contraste pondéré, Hautes Lumières et Ombres.
   - **Couleur** : Balance des blancs (Température Kelvin et Teinte vert-magenta), Saturation globale et Vibrance intelligente (amplification prioritaire des tons désaturés sans sursaturer les visages).
   - **Effets** : Clarté (contraste local par filtre passe-haut), Netteté (masque flou unsharp mask) et Grain photo procédural (bruit gaussien modulé selon la luminance).

---

### 2.2 Relais Studio ↔ Éditeur & Spécialisation des Rôles (Règle WYSIWYG)

Pour garantir une expérience professionnelle sans ambiguïté et un respect absolu de la règle d'or WYSIWYG :
- **Studio (Étalonnage Pur)** : Se concentre à 100% sur le transfert colorimétrique par 3D LUT (`HM_MKL_HM`, `MKL`, `Reinhard`, `HM`, `Oklab`, `Ambiance`, `Look`, `Zones` avec graphe de correspondances interactif `ZonePaletteVisualization`). L'étape 3 propose une organisation sans défilement en 4 onglets (**Algorithme**, **Grille 3D LUT**, **Lumière** avec Verrouillage de Luminance, **Couleur** avec Protection des Tons Chairs, Axe Neutre, Lissage Spatial 3D et Préservation des Couleurs Vives). Les paramètres moteur permettent également de sélectionner l'espace cible `.cube` (`sRGB`, `Display P3`, `Adobe RGB`, `Rec.709`).
- **Support Universel RAW & DNG** : Sélecteur SAF dédié, décodage EXIF/sRGB via `AndroidImageIoAdapter` et prise en charge DNG/RAW via `RawDecoder` Kotlin.
- **Guide des Outils Interactif Étendu (17 Outils Unifiés & Création de LUT)** : Couvre Recadrage, Courbes, Mixeur HSL, Étalonnage 3 Voies, Étalonnage Capteur, Netteté, Optique, Géométrie, Flou d'objectif, Effets & Grain, Transfert de style, Algorithmes, Masques OKLab, Grille 3D, Export `.cube`, Look Transfer et Espaces RVB Large Gamut.
- **Dialogue d'Exportation Haute Fidélité Réglable** : Choix direct dans la boîte de dialogue de la résolution cible (1080p FHD, 1440p QHD, 4K UHD, Natif), du format (JPEG, PNG) et de la qualité de compression avec estimation en temps réel du poids en Mo et des dimensions en pixels.
- **Bouton « Retoucher dans l'éditeur » (Étape 5)** : Permet de basculer instantanément le résultat de l'étalonnage Studio vers l'éditeur autonome en exportant la 3D LUT en cache (`editorCustomLutPath`). L'éditeur s'ouvre avec la photo source, la LUT préchargée, tous les curseurs à zéro et un affichage instantané sans délai de recalcul (parité WYSIWYG prouvée avec $\Delta \le 1$ niveau 8 bits).
- **Auto-Edit « LightCraft » dans l'Éditeur** : L'analyse optique logarithmique Rec. 2020 calibrée sur carte 18% est directement intégrée dans l'éditeur autonome, ajustant dynamiquement l'exposition, le contraste, les ombres, les hautes lumières et la vibrance de manière idempotente ($auto(auto(x)) == auto(x)$).
- **Presse-Papier Inter-Photos** : Copier et coller les réglages de développement complets d'une photo à l'autre via `EditorClipboardHolder` d'un simple geste tactile.

---

### 2.3 Mode "Éditeur Photo Seul" (Standalone Photo Studio) & Ergonomie Mobile

Un espace de création dédié accessible directement depuis la barre de navigation principale :
- **Retouche autonome** : Modifiez n'importe quelle photo de votre galerie sans nécessiter d'image de référence B.
- **Importation de LUTs externes & Presets dynamiques** : Chargez n'importe quel fichier `.cube` tiers et appliquez-lui le pipeline complet (Retravail Étape 2 + Grading Étape 3) ou piochez dans vos presets personnalisés sans dépendance de styles en dur.
- **Prévisualisation GPU Instantanée à 2 Étages (AGSL RuntimeShader & ColorMatrix)** :
  - *Étage 1 (GPU / < 1 ms, 60–120 FPS)* : Rendu instantané sur 100% des outils (Exposition, Contraste, Balance des blancs, Courbes paramétriques et Courbes par points RGB/Rouge/Vert/Bleu via 1D LUT $256\times 1$, Mixeur HSL 8 bandes à 3 curseurs alignés Teinte/Saturation/Luminance, Point Color, Roues Color Grading 3 voies, Étalonnage capteur, Vignettage, Grain et Netteté). Les toggles d'activation/désactivation de sections sont reflétés en temps réel. Le calcul opère par deltas relatifs ($\Delta = \text{actuel} - \text{Python}$).
  - *Étage 2 (Fidélité maximale avec throttle adaptatif & mémoire optimisée)* : Régulation intelligente du flux (`AdaptiveThrottleLatest`) calculant à un intervalle adaptatif $\approx 2.5\times$ la durée réelle du dernier rendu (borné entre 80 ms et 600 ms), collecte Compose lifecycle-aware (`collectAsStateWithLifecycle`) et mémoïsation des `ImageBitmap` et deltas GPU. 1 seul calcul moteur `:engine` en vol à la fois, conservation de la dernière demande et exécution finale garantie au relâchement. Les réponses obsolètes sont ignorées par `requestId` séquentiel et la synchronisation différentielle $\Delta = P_n - P_k$ supprime tout clignotement ou saut visuel.
- **Physique de Recadrage & Redressement Fluide (`CropPhysics`)** :
  - *Verrouillage strict des ratios & transformations rapides* : Libre, Original, Carré 1:1, Portrait 4:5, Photo 3:2, Cinéma 16:9 calculés sur les pixels physiques réels ($k = \frac{W_{\text{image}}}{H_{\text{image}} \cdot R_{\text{target}}}$), avec rotation rapide $\pm 90^\circ$ et miroir horizontal sans perte.
  - *Ergonomie tactile pro* : 8 poignées (équerres L-brackets blanches de 3 dp avec ombre portée, encoches centrales) et zones de capture généreuses (44 dp).
  - *Grille des tiers dynamique* : Fading fluide de la grille (`gridAlpha`) visible uniquement pendant le déplacement.
  - *Redressement d'horizon GPU 120 FPS* : Rotation en temps réel de l'image sous la grille de niveau fixe, avec découplage du buffer de prévisualisation (zéro rétrécissement récursif).
- **Courbes de Tonalité Spline Monotone (Fritsch-Carlson)** :
  - *Parité mathématique 100%* : Algorithme Hermite monotone garantissant l'absence totale d'oscillations et d'inversions de pente.
  - *Manipulation tactile par delta relatif* : Zéro saut visuel au toucher, création/sélection intuitive, retour haptique et coordonnées RVB dynamiques [0, 255].
- **Gestionnaire de Projets d'Édition Non-Destructifs** :
  - *Persistance Sidecar Atomique* : Sauvegarde automatique débouncée des sessions dans `filesDir/projects/<id>/` (`project.json`, photo locale et vignette d'aperçu).
  - *Écran d'accueil Pro* : Historique des projets récents avec vignettes, métadonnées relatives, renommage, duplication et suppression sécurisée.
- **Pile Annuler / Rétablir (Undo/Redo) Profonde & Coalescence de Gestes** :
  - Coalescence des micro-ticks de curseurs (un seul snapshot par geste tactile), plafond FIFO de 50 états, couverture intégrale de tous les réglages Étape 2/3, modèles Lightroom et recadrage.
- **Partage Avancé & Fiche Recette** :
  - Dialogue d'exportation étendu permettant de partager la 3D LUT `.cube`, la vignette haute fidélité `.png` et la fiche recette de développement au format JSON.
- **Expérience tactile haut de gamme** :
  - **Comparaison tactile robuste** : Appui maintenu (`HOLD_TO_COMPARE`) avec détection stationnaire de 400 ms sur toute la surface et relâchement garanti sans blocage.
  - **Pinch-to-zoom & Panoramique synchronisés** : Inspectez les détails jusqu'à $4\times$, réinitialisable par double-tap ($1\times$).
  - **Double-tap Reset** : Double-cliquez sur n'importe quel curseur pour le ramener à sa valeur neutre.
  - **Histogramme RVB temps réel** : Analyse dynamique des canaux Rouge, Vert, Bleu superposable à l'image, agrandissable en HUD étendu.

---

### 2.4 Système de Presets d'Édition (`.szlpreset` v2)

- **Format ouvert et versionné (Schéma v2)** : Fichiers JSON légers (`.szlpreset`) enregistrant la totalité de vos réglages (Étape 2, Étape 3, métadonnées, chemin de la LUT associée et miniature encodée) avec migration automatique et rétro-compatibilité totale avec les anciens formats non versionnés.
- **Opérations étendues** :
  - Sauvegarder, appliquer, supprimer, dupliquer et renommer des presets.
  - Importer et exporter des fichiers `.szlpreset` autonomes pour le partage entre appareils.

---

### 2.5 Qualité d'Image HD & Exportation Conforme Adobe 3D LUT (`.cube`)

- **Conformité stricte Adobe** : Ordre de parcours $B \to G \to R$ (le canal Rouge varie le plus rapidement dans le fichier texte).
- **Assainissement des données** : Clamping rigoureux dans $[0.0, 1.0]$, remplacement des valeurs `NaN` et `Inf`, en-têtes standardisés reconnus par DaVinci Resolve, Premiere Pro, Final Cut Pro, Photoshop, CapCut et les moniteurs de tournage SmallHD / Atomos.
- **Baking complet des 3 Étapes** : Tous les réglages colorimétriques de l'Étape 1, de l'Étape 2 et de l'Étape 3 sont fusionnés dans la table `.cube` exportée (avec contournement automatique des effets 2D spatiaux non-linéaires).
- **Tiling Mémoire Anti-OOM (Images > 12 MP)** : Traitement vectorisé par blocs/tranches de rangées (plafond 2 Mpx par tranche) garantissant une empreinte RAM minimale ($< 100\text{ Mo}$) et zéro artefact de raccord aux bords de tuiles, même sur des photographies de 50 à 100 Mpx.
- **Préservation Intégrale des Métadonnées EXIF** : Conservation automatique de l'orientation (normalisée à 1 pour éviter toute double rotation), de l'appareil, de l'objectif, de l'exposition et des données de capture.

---

### 2.6 Design System Multi-Thèmes, Accessibilité (WCAG AA) & Finition Pro

- **4 Thèmes prédéfinis + Thème UI dynamique depuis une LUT** :
  - *Ambre Noir* : Esthétique studio cinématographique sombre d'origine.
  - *Cyan Studio* : Ambiance chambre noire professionnelle cyan profond.
  - *OLED Noir Absolu* : Fond 100% noir pour économie de batterie sur écrans AMOLED.
  - *Lumière du Jour* : Thème clair à fort contraste pour utilisation en extérieur sous le soleil.
  - *Thème depuis LUT / `.cube`* (`LutThemeGenerator`) : Génération interactive d'un thème UI complet à partir de n'importe quel preset ou fichier `.cube` importé, avec contraste garanti WCAG AA ($\ge 4.6:1$).
- **Finition Pro UI/UX & Ergonomie Flagship** :
  - *En-têtes fixes & repères de scroll* : `SzlScreenTopBar` épinglé hors scroll sur tous les onglets (Studio, Éditeur, Bibliothèque, Réglages, Guide, Maintenance) avec séparateur discret dynamique (`SzlScrollHairlineDivider` sur `canScrollBackward`) et hauteur normalisée.
  - *Edge-to-Edge, Clavier & Retour système* : Zéro double inset système, `imePadding()` sur les champs de recherche et feuilles modales, et `BackHandler` hiérarchisés (annulation du recadrage, repli de l'histogramme, effacement de recherche Guide, fermeture Maintenance).
  - *Stabilité 360 dp & Micro-interactions* : Transitions douces (`150–200 ms`), zéro troncature/wrapping disgracieux, retour haptique léger uniforme, confirmations snackbar sur les actions critiques (thème appliqué, reset, nettoyage cache) et cibles tactiles $\ge 48\text{ dp}$ WCAG AA.
- **Zéro Flash au Démarrage & Zéro Artefact** : Démarrage synchronisé avec `windowBackground`, bascule à chaud sans perte d'état et tests de contraste WCAG AA validés par test JVM.

---

### 2.7 Centre d'Aide & Guide Interactif des 17 Outils Photographiques

Pour accompagner les photographes sans encombrer le flux d'édition :
- **Catalogue complet des 17 outils** : Fiches détaillées pour le Recadrage & Redressement, Courbes de tonalité, Mixeur HSL, Color Grading, Profils capteur, Détails & Netteté, Corrections optiques, Déformation géométrique, Flou d'objectif bokeh, Effets & Grain, LUTs 3D, Transfert de style, Algorithmes, Masques OKLab, Grille 3D, Look Transfer et Espaces RVB Large Gamut.
- **Comparateur Tactile Unifié `DoubleViewComparison`** : Modes Split-Wipe (rideau draggable), Side-by-Side (côte à côte), Hold-to-Compare (appui maintenu) et **LUT A vs LUT B**.
- **Démonstrations Réelles & Effets Pré-rendus en Cache** : Intégration de photographies réelles d'étalonnage (`guide_sample_depart.jpg`, `guide_sample_etalonnee.jpg`, `guide_sample_reference.jpg`) avec génération et mise en cache mémoire d'effets contextuels fluides pour chaque outil.
- **Navigation Hiérarchique Sans Faille** : Le retour arrière depuis un outil ramène directement à la liste des outils sans quitter inopportunément la section d'aide.

## 3. Architecture Technique

StealZaLUT Mobile s'appuie sur une Clean Architecture réactive (navigation principale en 4 onglets : **Studio**, **Éditeur**, **Bibliothèque**, **Réglages**) liant l'UI déclarative Jetpack Compose au moteur **100 % Kotlin JVM pur (`:engine`)** :

```mermaid
graph TD
    subgraph UI ["Couche Présentation Jetpack Compose (4 Onglets)"]
        StudioScreen["Studio Live Unifié\n(Looks • Réglages • Zones • Explorer\nLook Matrix 2x2 • Export Sheet)"]
        EditorScreen["Éditeur Photo Autonome\n(StandaloneEditorScreen.kt)"]
        ProfileScreen["Bibliothèque & Carrousel\n(Galerie 3×3 • Presets • Import .cube)"]
        SettingsScreen["Réglages & Thèmes\n(SettingsScreen.kt + Guide)"]
    end

    subgraph VM ["Couche Métier & Cache Android"]
        LiveVM["StudioLiveViewModel.kt\n(LOD Progressif • GPU 120 FPS • RenderBitmapCache)"]
        MainVM["StealZaLutViewModel.kt\n(EditorSession • Presets • AppContainer)"]
        DataLayer["HybridCatalogSource (Local/R2)\nUnsplashPhotoSource • RecentSourcePhotosStore (TTL 7j)"]
    end

    subgraph CoreEngine ["Moteur 100 % Kotlin JVM Pur (:engine)"]
        Transfer["ColorTransfer & LookTransfer\n(HM-MKL-HM, MKL, HM, Reinhard, OKLab, Ambiance)"]
        Zones["Zones & K-Means OKLab\n(ZoneTransfer • Poids sélectifs • Masques)"]
        LutEngine["LutGenerator • LutRefiner • BatchLutPreviewer\n(Treillis 33³/65³ • Trilinear • Adobe .cube)"]
        Analysis["LocalColorAnalyzer • AutoLutCalibrator\n(OKLCH • Complémentaires • Auto-Edit Rec. 2020)"]
        Raw["RawDecoder (DNG/TIFF) & LightroomColorPipeline"]
    end

    UI --> LiveVM & MainVM
    LiveVM --> DataLayer & CoreEngine
    MainVM --> CoreEngine
```

---

## 4. Tests, Sécurité et Instructions de Build

### Prérequis
- **Android Studio / SDK** : `compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`
- **JDK** : Version 25 (`gradle/gradle-daemon-jvm.properties`)

### Validation Design System & Tests unitaires (`:engine` + `:app`)
```powershell
.\gradlew.bat :engine:test :app:testDebugUnitTest --quiet
.\gradlew.bat :app:assembleRelease --quiet
```
> **Garde-fous Design System & Durcissement :** `DesignSystemGuardTest.kt` (complété localement par `scripts/check_guard_violations.py` s'il est présent), `androidx.profileinstaller` + `app/src/main/baseline-prof.txt`, `file_paths.xml` cloisonné, règles `backup_rules.xml` / `data_extraction_rules.xml`, Predictive Back SDK 36. Voir [SECURITY.md](SECURITY.md) et [CONTRIBUTING.md](CONTRIBUTING.md).

---

## 5. Index de la Documentation

| Document | Rôle |
| :--- | :--- |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Architecture système complète, pipeline 3 étapes et parité Desktop ↔ Mobile |
| [CODING_STANDARDS.md](CODING_STANDARDS.md) | Normes de développement Kotlin/Android & Python, règles WYSIWYG et tests |
| [PROGRESS.md](PROGRESS.md) | Tableau de bord synthétique de l'avancement du portage moteur Kotlin |
| [docs/AUDIT_ET_AVANCEMENT.md](docs/AUDIT_ET_AVANCEMENT.md) | Rapport d'avancement, audit sécurité/bugs/GitHub, code mort et roadmap |
| [docs/DECISIONS.md](docs/DECISIONS.md) | Registre des décisions d'architecture (ADR-01 à ADR-24) |
| [docs/ARCHITECTURE_AUDIT.md](docs/ARCHITECTURE_AUDIT.md) | Audit initial des options moteur (Python vs Rust vs Kotlin) et benchmarks |
| [docs/CRASH_AUDIT.md](docs/CRASH_AUDIT.md) | Analyse des crashes mémoire/stabilité et plan de remédiation |
| [docs/design-system.md](docs/design-system.md) | Design System Material 3, tokens, thèmes et guide de modularité |

---

## 6. Licence
Projet sous licence [MIT](LICENSE).
Inspiré par le projet original [StealZaLUT Desktop](https://github.com/whoismathieu/stealzalut.git) par Mathieu.

*Dernière mise à jour : 6 décembre 2026*
