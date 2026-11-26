# Suivi d'Avancement StealZaLUT Mobile

## Métriques Avant / Après
- Violations garde (`check_guard_violations.py`) : 0
- Tests Kotlin JVM : `42` (`:engine`) + `133` (`:app`) = `175/175` passés (`0` échec, `0` skip)
- APK Release (`app-release-unsigned.apk`) : `4.54 MiB` (`4 755 955` o), `assets/dexopt/baseline.prof`, `0` fichier Python, `.so` alignés 16 KB
- Émulateur `Medium_Phone_API_36.1` (`x86_64`, `2013620 kB` RAM) : Cold start `4252 / 3129 / 2930 ms`, RAM `35 900 kB` PSS (`135 956 kB` RSS)
- Latence pipeline (`GateG0BenchmarkTest`) : Preview 1024 px `24,62 ms` froid / `9,42 ms` chaud ; 24 MP `215,33 ms`
- SDK Android : `compileSdk = 36`, `targetSdk = 36`, Edge-to-Edge & Predictive Back actifs
- Parité Upstream (`whoismathieu/stealzalut`) : `LookTransfer`, `Oklab`, `RgbSpaces` (sRGB / Display P3 / Adobe RGB / Rec.709), `preserveVivid`, Lightroom JSON/XMP

## Fait
- [x] Moteur Kotlin K1–K5 (`:engine`) et parité Golden Master validés
- [x] Merge `chore/remove-chaquopy` sur `main` et suppression complète de Chaquopy/Python
- [x] Raccordement production `EngineManager` + `AndroidImageIoAdapter` (EXIF, ColorSpace sRGB, `ExportMemoryGuard`)
- [x] Parité Upstream : `LookTransfer`, `RgbSpaces`, `preserveVivid`, `OKLAB` + UI Compose i18n (EN/FR/ES) & 17 guides
- [x] Durcissement SDK 36 (`file_paths.xml`, `backup_rules.xml`, `data_extraction_rules.xml`, `SECURITY.md`, `CONTRIBUTING.md`)
- [x] Baseline Profiles (`androidx.profileinstaller` + `baseline-prof.txt`), nettoyage branches locales & warnings Compose
- [x] Correctifs P0 (`GpuPreviewEngine`, `AdaptiveThrottleLatest`, `EditorSessionDelegate`, `EditorCropOverlay`, `MonotoneCubicSpline`, `LightroomSerializer`/`Deserializer` XMP + XXE)
- [x] Studio Live Unifié (4 onglets `Looks / Réglages / Zones / Explorer`, Look Matrix 2×2 modulable, Comparateur A/B LUT, Export BottomSheet intégré, suppression `PalettesScreen` / wizard 5 étapes)
- [x] Moteur d'analyse locale OKLCH (`LocalColorAnalyzer`, `AutoLutCalibrator` + ML Kit Face Detection, `BatchLutPreviewer`, LOD Progressif 384/1024/2048 px + `RenderBitmapCache` LRU 32 Mo)
- [x] Explorer Unifié (Catalogue Local/R2 `HybridCatalogSource` + `UnsplashPhotoSource` avec cache TTL 30 min, debounce & circuit-breaker)
- [x] Profil style Instagram (`HorizontalPager` Carrousel interactif), Réglages modernisés (Carrousel 4 Thèmes + Jauge Stockage) et `RecentSourcePhotosStore` (TTL 7j, suppression unitaire, anti-duplication)
- [x] Zones de Couleurs sélectives non-destructives (poids par zone 0–150 %, masque RAM, support presets/`.cube`)

## En cours
- [x] Validation finale Unit Tests + Documentation GitHub synchronisée (0 lien cassé)

## Décisions
- ADR-24 / ADR-25 : Moteur 100 % Kotlin JVM pur par bandes & contrat Golden Master
- ADR-26 : Bascule production, parité upstream, durcissement SDK 36 & Baseline Profiles
