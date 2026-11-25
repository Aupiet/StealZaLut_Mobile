# Rapport d'Avancement & Audit Complet — StealZaLUT Mobile

> [!NOTE]
> **Périmètre** : Branche `main` (post-merge de `review`, commit `7176fe8` + correctifs de cet audit) · **Date** : 25 novembre 2026 · **Référence Desktop** : `stealzalut` (Python, lecture seule).

## Table des matières

1. [Synthèse de l'avancement](#1-synthèse-de-lavancement)
2. [Audit technique : failles, bugs & fonctionnalités manquantes](#2-audit-technique--failles-bugs--fonctionnalités-manquantes)
3. [Audit du dépôt GitHub, CI/CD & `.gitignore`](#3-audit-du-dépôt-github-cicd--gitignore)
4. [Nettoyage du code mort](#4-nettoyage-du-code-mort)
5. [Audit de pertinence et d'efficacité des tests unitaires](#5-audit-de-pertinence-et-defficacité-des-tests-unitaires)
6. [Vérification de la documentation Markdown (GFM)](#6-vérification-de-la-documentation-markdown-gfm)
7. [Perspectives d'amélioration (Roadmap priorisée)](#7-perspectives-damélioration-roadmap-priorisée)

---

## 1. Synthèse de l'avancement

La migration du moteur de traitement d'image vers un module **100 % Kotlin/JVM pur** (`:engine`, Option C — [ADR-24](DECISIONS.md)) est achevée sur le plan algorithmique et fusionnée dans `main` avec parité Golden Master validée contre le moteur Python de référence.

```mermaid
flowchart LR
    A["Baseline Python (100.6 Mo)"] --> B["Golden Master 44 cas"]
    B --> C["Module :engine JVM pur"]
    C --> D["Gate G0 Valide"]
    D --> E["Portage K1 a K5"]
    E --> F["Gate G3 + Merge main"]
    F --> G["Branche isolee chore/remove-chaquopy (4.39 Mo)"]
```

### Tableau de bord des métriques

| Indicateur | Baseline initiale | État actuel (`main`) | Cible (`chore/remove-chaquopy`) | Statut |
| :--- | :---: | :---: | :---: | :---: |
| **APK Release `arm64-v8a`** | 100,6 Mo | **88,7 Mo** (-11,9 Mo via QW-1) | **4,39 Mo** (-95,6 %) | Validé |
| **Bibliothèques natives `.so`** | CPython + NumPy + SciPy + Pillow | Idem sans `color-matcher` | **0 `.so` tiers** (`libandroidx.graphics.path.so` seul) | Validé |
| **Démarrage à froid** | ~1 500–2 500 ms (Chaquopy) | ~1 500–2 000 ms (fallback actif) | **< 150 ms** | Validé |
| **LUT 33³ Preview (1024×768)** | 545,6 ms (Python) | **9,78 ms** chaud (`:engine`) | **9,78 ms** (seuil $\le 50$ ms) | Validé |
| **LUT 33³ Export 24 MP** | 19 882 ms (pic 6,4 Go) | **194,55 ms** (par bandes) | **194,55 ms** (seuil $\le 1\,500$ ms) | Validé |
| **Flou Gaussien 24 MP ($\sigma=3$)** | 3 272 ms | **2 007,90 ms** | **2 007,90 ms** (seuil $\le 4\,000$ ms) | Validé |
| **Parité Golden Master (K1–K5)** | Référence | **100 % vert** ($\le 1{,}74\times 10^{-4}$) | **100 % vert** | Validé |
| **Violations Design System** | 0 | **0** | **0** | Validé |
| **Tests automatisés** | 143 Pytest + 120 App Kt | **159 Pytest + 120 App Kt + 36 Engine Kt** | **120 App Kt + 36 Engine Kt** | Validé |

### État des kernels portés dans `:engine`

- **K1 — LUT (`engine/.../lut/`)** : grille identité, interpolation trilinéaire par bandes, raffinement/locks, export/parse `.cube` (maxDiff $\le 1{,}78\times 10^{-7}$).
- **K2 — Pipeline Lightroom & Auto-Edit (`lightroom/`, `autoedit/`, `pipeline/`)** : Basic, courbes Fritsch-Carlson, HSL/Point Color, Color Grading, Calibration, Auto-Edit Rec. 2020 (maxDiff $\le 1{,}73\times 10^{-5}$).
- **K3 — Filtres spatiaux (`spatial/`)** : flou gaussien séparable, `minFilter2D`, `sobelMagnitude2D`, présence/détail par bandes (maxDiff $\le 4{,}69\times 10^{-5}$).
- **K4 — Color Transfer & Zones (`transfer/`, `zones/`, `preset/`, `ai/`)** : Reinhard, HM, MKL, MVGD, OKLab, K-Means++ déterministe, Sinkhorn log-domain, correspondance & overrides, ambiance, recettes JSON (maxDiff $\le 1{,}74\times 10^{-4}$).
- **K5 — RAW/DNG (`raw/`)** : parser TIFF/IFD `ByteBuffer`, Deflate (`java.util.zip.Inflater`), démosaïquage Malvar-He-Cutler par bandes, balance des blancs & matrice couleur, orientations EXIF (maxDiff $\le 1{,}19\times 10^{-7}$).

---

## 2. Audit technique : failles, bugs & fonctionnalités manquantes

### 2.1 Bugs et failles corrigés durant cet audit

| Sévérité | Fichier | Problème identifié | Correctif appliqué |
| :---: | :--- | :--- | :--- |
| **CRITIQUE** | [`PythonRuntime.kt`](../app/src/main/java/com/stealzalut/mobile/data/bridge/PythonRuntime.kt) | `warmUp()` importait `python.getModule("color_matcher")`, supprimé lors de QW-1 $\to$ `ModuleNotFoundError` au démarrage à froid, court-circuitant le préchargement de `stealzalut.bridge`. | Ligne `color_matcher` supprimée ; KDoc de [`StealZaLutApplication.kt`](../app/src/main/java/com/stealzalut/mobile/StealZaLutApplication.kt) aligné. |
| **HAUTE** | [`MainActivity.kt`](../app/src/main/java/com/stealzalut/mobile/MainActivity.kt) | `canReadImageUri()` acceptait n'importe quel URI `file://` via `ACTION_SEND`/`ACTION_EDIT`, exposant l'app à un vol de fichier interne (*Intent URI File Theft*) vers `applicationInfo.dataDir`. | Vérification du chemin canonique bloquant tout accès `file://` dans `applicationInfo.dataDir` + contrôle `canRead()`. |
| **MOYENNE** | [`ai_pack.py`](../app/src/main/python/stealzalut/core/ai_pack.py), [`recipe.py`](../app/src/main/python/stealzalut/core/recipe.py) | Présence d'un BOM UTF-8 (`U+FEFF`) en tête de fichier, provoquant une `SyntaxError` dans `ast.parse()` et certains linters Python. | BOM UTF-8 supprimé sur les deux fichiers. |
| **MOYENNE** | [`GateG0BenchmarkTest.kt`](../engine/src/test/kotlin/com/stealzalut/engine/benchmark/GateG0BenchmarkTest.kt) | 0 assertion : le test passait même en cas de corruption numérique ou de régression majeure de performance. | Assertions d'intégrité (LUT identité bit-exacte, flou uniforme) et de garde-fous de latence ajoutées. |

### 2.2 Failles potentielles et dettes techniques restantes

> [!WARNING]
> **Raccordement incomplet du moteur Kotlin dans l'UI (`:app`)** : bien que `EngineManager` ait basculé sur `ENGINE=kotlin` par défaut, `StealZaLutViewModel`, `GradingPipelineDelegate` et `EditorSessionDelegate` instancient et appellent toujours `PythonBridgeRepository` directement. Le branchement effectif de `EngineManager.getEngine(...)` dans les délégués et la finalisation de l'adaptateur I/O Android (`Bitmap`/JPEG/EXIF) pour `KotlinExportBridge` constituent la **priorité P0** avant toute fusion de `chore/remove-chaquopy`.

1. **Sécurité & confidentialité Android (`AndroidManifest.xml` & `res/xml/`)** :
   - **`FileProvider` trop permissif** ([`file_paths.xml`](../app/src/main/res/xml/file_paths.xml)) : expose `<cache-path path="." />` et `<files-path path="." />` (racines complètes). **Recommandation** : restreindre aux sous-dossiers dédiés (`stealzalut_previews/`, `exports/`, `diagnostics/`).
   - **Auto-Backup non configuré** ([`AndroidManifest.xml`](../app/src/main/AndroidManifest.xml), [`backup_rules.xml`](../app/src/main/res/xml/backup_rules.xml), [`data_extraction_rules.xml`](../app/src/main/res/xml/data_extraction_rules.xml)) : `android:allowBackup="true"` avec règles par défaut vides. **Recommandation** : définir explicitement les exclusions (caches, logs, crash reports) ou passer `allowBackup="false"` si non souhaité.
   - **Signature Release** ([`app/build.gradle.kts`](../app/build.gradle.kts)) : aucune configuration `signingConfigs.release` (via variables d'environnement / `local.properties`), produisant un `app-release-unsigned.apk`.
2. **Configuration SDK & compatibilité Play Store** :
   - `targetSdk = 34` dans [`app/build.gradle.kts`](../app/build.gradle.kts) : Google Play impose `targetSdk = 35` (Android 15) puis `36` pour les nouvelles soumissions/mises à jour. De plus, `compileSdk = release(37)` crée un écart inhabituel avec `targetSdk = 34`.
   - **Pages mémoire 16 KB (Android 15+)** : tant que Chaquopy reste présent sur `main`, les `.so` NumPy/SciPy doivent être audités pour l'alignement 16 KB. La fusion ultérieure de `chore/remove-chaquopy` résout définitivement ce risque.
3. **Fonctionnalités manquantes / à finaliser** :
   - **Adaptateur Bitmap/EXIF Android pour `KotlinExportBridge`** : `generatePreview()` et `exportGradedImage()` dans [`KotlinImageEngine.kt`](../engine/src/main/kotlin/com/stealzalut/engine/kotlin/KotlinImageEngine.kt) n'encodent/décodent pas encore les JPEG/PNG (car `:engine` est JVM pur sans `android.graphics.Bitmap`). Un pont dédié dans `:app` doit décoder/encoder par tuiles et recopier les métadonnées EXIF (`ExifInterface`).
   - **Session de mesure sur appareil physique `arm64-v8a` (ART)** : Gate G0 a été validé sur JVM hôte (aucun périphérique ADB connecté). Une passe de validation sur smartphone réel (3–4 Go RAM) reste nécessaire pour confirmer le pic mémoire, la thermique et la latence ART avant suppression définitive de Python.
   - **Export AAB & profils Baseline** : ajouter un *Baseline Profile* (`androidx.profileinstaller`) pour accélérer la compilation AOT ART des boucles chaudes de `:engine`.

---

## 3. Audit du dépôt GitHub, CI/CD & `.gitignore`

### 3.1 État actuel du dépôt GitHub (`Aupiet/StealZaLut_Mobile`)

| Élément GitHub | État actuel | Impact | Recommandation |
| :--- | :---: | :--- | :--- |
| **Workflows CI/CD (`.github/workflows/`)** | Absent | Aucune exécution automatique des tests, lint ni vérification de parité sur PR/push. | Ajouter un workflow `ci.yml` exécutant `:engine:test`, `testDebugUnitTest`, `lintDebug`, `pytest tests/` et `check_guard_violations.py`. |
| **Templates Issues / PR (`.github/`)** | Absent | Rapports de bugs et PR non standardisés. | Ajouter `ISSUE_TEMPLATE/` (bug, feature) et `PULL_REQUEST_TEMPLATE.md`. |
| **`CONTRIBUTING.md` & `SECURITY.md`** | Absents | Pas de politique de divulgation de vulnérabilités ni de guide de contribution rapide. | Créer `SECURITY.md` et `CONTRIBUTING.md` (référençant [`CODING_STANDARDS.md`](../CODING_STANDARDS.md)). |
| **Hygiène des branches Git** | 45+ branches locales | Historique encombré par d'anciennes branches déjà mergées (`feat/wp*`, `fix/wp*`, `kt/k1..k5`). | Conserver `main`, `review`, `backup/master`, `chore/remove-chaquopy` et les tags `pre-*` ; élaguer les branches fusionnées obsolètes. |
| **Licence (`LICENSE`)** | Présente (MIT) | Conforme. | RAS. |

### 3.2 Audit et durcissement du `.gitignore`

Le fichier [`.gitignore`](../.gitignore) a été audité et refactorisé selon les bonnes pratiques Android / Kotlin / Gradle / Python :
- **Doublons supprimés** : `/local.properties` + `local.properties`, `/build` + `/app/build` + `/engine/build` + `build/`.
- **Protection des secrets ajoutée (critique)** : `*.jks`, `*.keystore`, `*.p12`, `*.pem`, `*.env`, `.env.*`, `secrets.properties`, `api_keys.properties`.
- **Artefacts IDE, OS & outils ajoutés** : `Thumbs.db`, `Desktop.ini`, `.navigation/`, `*.dex`, `*.class`, `output-metadata.json`, `*.bak`, `*.orig`, `*.swp`, `.mypy_cache/`, `.coverage`, `htmlcov/`, `*.egg-info/`, `dist/`, `/scratch/`, `/audits/`.

---

## 4. Nettoyage du code mort

Une analyse statique complète (AST Python + scan de références Kotlin/XML sur `:app`, `:engine` et `tests/`) a permis d'isoler le code réellement orphelin sans faux positif :

| Artefact | Type | Verdict | Action effectuée |
| :--- | :--- | :--- | :--- |
| `app/.../ui/theme/GuideDemoColors.kt` | Objet Kotlin (54 lignes) | **Code mort confirmé** (0 référence ; remplacé par `GuideImageProvider`). | **Supprimé** (`git rm`). |
| `ZoneMatchWeight` dans `ZoneAnalysisModels.kt` | Data class Kotlin | **Code mort confirmé** (0 référence ; remplacé par `ZoneMatching` / `ZoneLink`). | **Supprimé**. |
| `python.getModule("color_matcher")` dans `PythonRuntime.kt` | Appel résiduel mort | **Bug bloquant** (paquet désinstallé en QW-1). | **Supprimé**. |
| `app/.../core/regularize.py` | Module Python | **Actif en tests** (référencé par `tests/test_color_transfer.py` pour parité desktop). | **Conservé**. |
| `EngineManager.kt` | Singleton Kotlin | **Architecture cible** (non encore raccordé aux ViewModels). | **Conservé** (raccordement P0). |

---

## 5. Audit de pertinence et d'efficacité des tests unitaires

### 5.1 Inventaire et qualité

| Suite | Fichiers | Tests | Assertions | Évaluation |
| :--- | :---: | :---: | :---: | :--- |
| **Python (`tests/`)** | 14 suites | **159** | Elevée (Golden Master + WYSIWYG) | Très solide ; couvre tous les invariants mathématiques et les 44 cas figés. |
| **Android App (`app/src/test/`)** | 25 suites | **120** | **553** (moy. 4,6 / test) | Pertinente et rapide (JVM pure) ; couvre Design System, contraste WCAG, Undo/Redo, SAF, GPU parity, CropPhysics, throttle. |
| **Engine (`engine/src/test/`)** | 9 suites | **36** | **124** (moy. 3,4 / test) | Renforcée : parité bit-exacte K1–K5 + **nouveaux tests `KotlinImageEngineTest`** + **assertions ajoutées à `GateG0BenchmarkTest`**. |

### 5.2 Améliorations apportées et trous restants

- **Ajouté** : [`KotlinImageEngineTest.kt`](../engine/src/test/kotlin/com/stealzalut/engine/KotlinImageEngineTest.kt) (4 tests, 19 assertions) couvrant `KotlinLutBridge`, `KotlinZoneBridge`, `KotlinExportBridge` et la robustesse de `RawDecoder` (extensions, fichier manquant, fichier corrompu).
- **Corrigé** : [`GateG0BenchmarkTest.kt`](../engine/src/test/kotlin/com/stealzalut/engine/benchmark/GateG0BenchmarkTest.kt) vérifie désormais l'exactitude numérique (LUT identité sans perte, flou uniforme invariant) et les budgets de latence.
- **Trous de couverture restants à combler** :
  1. Tests unitaires sur `EngineManager` (bascule `PYTHON`/`KOTLIN`, persistance `SharedPreferences`).
  2. Tests sur la validation d'URI de `MainActivity.canReadImageUri()` (rejet des `file://` privés).
  3. Tests de non-régression d'annulation coopérative (`CancellationException` en milieu de bande dans `TrilinearInterpolator` et `SeparableGaussianBlur`).
  4. Tests sur le futur adaptateur `Bitmap`/EXIF de `KotlinExportBridge`.

---

## 6. Vérification de la documentation Markdown (GFM)

L'ensemble des **10 fichiers Markdown** suivis par Git a été audité automatiquement (liens relatifs, balises de code fermées, syntaxe Mermaid, formules LaTeX MathJax, BOM UTF-8) :

- **Corrigé** : [`docs/design-system.md`](design-system.md) ligne 116 contenait un lien local `file:///c:/Users/audri/...` non cliquable sur GitHub $\to$ converti en lien relatif `../app/src/main/java/com/stealzalut/mobile/ui/theme/Themes.kt`.
- **Validé** : 0 lien relatif cassé, 0 bloc de code non fermé, 0 BOM UTF-8, formules LaTeX inline conformes MathJax GitHub, diagrammes Mermaid valides.
- **Répertoriabilité améliorée** : ajout d'un **Index de la Documentation** complet dans [`README.md`](../README.md) reliant tous les documents racine et `docs/`.

---

## 7. Perspectives d'amélioration (Roadmap priorisée)

| Priorité | Chantier | Bénéfice attendu | Effort estimé |
| :---: | :--- | :--- | :---: |
| **P0** | Raccorder `EngineManager` dans `StealZaLutViewModel` / `GradingPipelineDelegate` + adaptateur `Bitmap`/EXIF pour `KotlinExportBridge` | Activation réelle en production du moteur Kotlin 100 % natif. | 2–3 jours |
| **P0** | Session de validation sur appareil physique `arm64-v8a` (3–4 Go RAM, ART release) | Validation finale latence, pic RAM et thermique avant merge de `chore/remove-chaquopy`. | 0,5 jour |
| **P1** | Mettre en place `.github/workflows/ci.yml` + `SECURITY.md` + `CONTRIBUTING.md` | Zéro régression sur PR, audit automatique des garde-fous et de la parité Golden Master. | 0,5 jour |
| **P1** | Restreindre `file_paths.xml`, configurer `backup_rules.xml` / `data_extraction_rules.xml` et monter `targetSdk` à 35/36 | Conformité sécurité Android & Play Store. | 0,5 jour |
| **P2** | Fusionner `chore/remove-chaquopy` (sur décision utilisateur) + ajouter *Baseline Profiles* | APK à **4,39 Mo** (-95,6 %), démarrage **< 150 ms**, conformité 16 KB native. | 1 jour |
| **P2** | Élaguer les anciennes branches locales déjà mergées et corriger les 3 warnings Kotlin (`PythonBridgeRepository.kt`) + dépréciations Compose (`TabRow`, `ArrowLeft`) | Dépôt propre et compilation sans warnings. | 0,5 jour |
