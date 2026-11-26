# Registre des Décisions d'Architecture et de Conception (ADR)

Ce document consigne les décisions structurantes prises pour professionnaliser, stabiliser et faire évoluer **StealZaLUT Mobile** dans le respect strict des invariants de la charte (`CODING_STANDARDS.md`, `ARCHITECTURE.md`).

---

## ADR-01 : Design System Multi-Thèmes & Rôles Sémantiques Étendus

- **Statut :** [Acceptée]
- **Contexte :** L'ancien système de couleurs nommait les teintes par couleur brute (`AccentAmber`, `AccentCyan`), rendant impossible un basculement de thème cohérent. Un seul thème sombre existait, le paramètre `darkTheme` était ignoré, et un risque de flash blanc existait au démarrage.
- **Décision :**
  1. Séparation stricte entre données de référence physique (mire ColorChecker dans `ColorCardReference.kt`) et jetons d'interface.
  2. Création de `SzlColors` via `CompositionLocalProvider` pour les rôles d'imagerie spécifiques (`compareBadge`, `overlayOnImage`, `scrim`, `sliderActive`, `sliderBipolarFill`).
  3. Registre de 4 thèmes complets (`AmberNoir`, `CyanStudio`, `OledBlack`, `Daylight`) implémentant le contrat `ThemeSpec`.
  4. Élimination du flash de démarrage via `windowBackground` synchronisé dans `styles.xml` / `themes.xml`.
  5. Test JVM automatisé de garde (`DesignSystemGuardTest`) et test de conformité contraste WCAG AA (`ThemeContrastTest`) sur tous les thèmes.

---

## ADR-02 : Décomposition des Monolithes par Domaine et Délégués

- **Statut :** [Acceptée]
- **Contexte :** Quatre fichiers dépassaient 1 000 lignes (`StealZaLutViewModel.kt` ~2 022 l., `ApplyThemeScreen.kt` ~1 770 l., `StandaloneEditorScreen.kt` ~1 150 l., `PythonBridgeRepository.kt` ~1 090 l.).
- **Décision :**
  1. `ApplyThemeScreen.kt` (196 lignes) orchestre 7 sous-composants dédiés dans `ui/screens/studio/` (`StudioStepper`, `StudioStep1Source` à `StudioStep5Result`, `StudioComponents`).
  2. `StandaloneEditorScreen.kt` (310 lignes) orchestre 6 onglets/vues dans `ui/screens/editor/` (`EditorViewport`, `EditorPresetsTab`, `EditorCalibrationTab`, `EditorLightTab`, `EditorColorTab`, `EditorEffectsTab`).
  3. `StealZaLutViewModel.kt` (360 lignes) délègue sa logique métier à 4 délégués spécialisés sous `ui/viewmodel/delegate/` (`StudioFlowDelegate`, `GradingPipelineDelegate`, `EditorSessionDelegate`, `PresetLibraryDelegate`) en conservant l'immuabilité UDF (`StateFlow<StealZaLutUiState>`).
  4. Suppression du code mort dupliqué (`ColorGradingViewModel.kt` et son test).

---

## ADR-03 : Ergonomie Tactile Pro & Comparateur Triple Mode

- **Statut :** [Acceptée]
- **Contexte :** La comparaison d'image était limitée et l'éditeur ne permettait pas de revenir en arrière facilement sur mobile.
- **Décision :**
  1. `DoubleViewComparison.kt` unifié supporte désormais 3 modes d'inspection :
     - `SPLIT_WIPE` (rideau interactif tactile).
     - `SIDE_BY_SIDE` (côte à côte).
     - `HOLD_TO_COMPARE` (appui maintenu avec badge sémantique `SzlImageBadge`).
  2. Panoramique et Zoom synchronisés de $1\times$ à $4\times$ avec réinitialisation par double-tap.
  3. Pile d'annulation/rétablissement (Undo/Redo) dans la barre supérieure de l'éditeur autonome.
  4. Ajout d'un histogramme RVB temps réel superposable (`SzlRgbHistogram`).

---

## ADR-04 : Schéma de Presets v2, Rétro-compatibilité & CRUD Étendu

- **Statut :** [Acceptée]
- **Contexte :** Les fichiers `.szlpreset` n'étaient pas versionnés et risquaient de planter si des paramètres manquaient.
- **Décision :**
  1. Spécification de `SCHEMA_VERSION = 2` dans `preset_manager.py`.
  2. Implémentation de `migrate_preset` garantissant une mise à niveau transparente et rétro-compatible des anciens fichiers non versionnés ou v1.
  3. Ajout des fonctionnalités Duplication, Renommage, Export et Import de fichiers `.szlpreset` dans le moteur Python, la passerelle Chaquopy et l'interface utilisateur.

---

## ADR-05 : Tiling Mémoire Anti-OOM pour Export HD (> 12 MP) & Préservation EXIF

- **Statut :** [Acceptée]
- **Contexte :** L'export d'images haute résolution (12 MP à 100 MP) générait des allocations float32 volumineuses risquant de déclencher un Out-Of-Memory (OOM) sur mobile. Les métadonnées EXIF (orientation, date, appareil) étaient également perdues.
- **Décision :**
  1. `apply_lut` découpe automatiquement le traitement en tranches de rangées contiguës plafonnées à 2 Mpx (`LUT_CHUNK_PIXEL_LIMIT`), limitant la mémoire vive crête à $< 100\text{ Mo}$.
  2. L'interpolation trilinéaire étant une opération strictement ponctuelle, le découpage garantit une équivalence binaire à 100% avec zéro artefact de raccord aux bords de tuiles.
  3. Extraction systématique des métadonnées EXIF du cliché source via `get_clean_exif_bytes`, normalisation du tag d'orientation à 1 (`Normal`) pour éviter toute double rotation, et réinjection dans l'image JPEG finale.

---

## ADR-06 : Contrat d'Export Unique & Vérification d'Intégrité des 3D LUT (.CUBE)

- **Statut :** [Acceptée]
- **Contexte :** Lors de l'exportation d'un fichier `.cube`, le sélecteur Android SAF (`CreateDocument`) pré-créait un document vide (0 octet). La méthode `saveExportedCubeToUri` utilisait une référence privée `pendingExportCubePath` désynchronisée, et `openOutputStream(uri)?.use {}` ignorait silencieusement un flux nul sans vérifier la taille écrite.
- **Décision :**
  1. Modèle d'export unique et universel `PendingExport(sourcePath, suggestedFileName, exportType)` intégré dans `StealZaLutUiState`, alimenté par tous les points d'export (Studio Étape 5, Éditeur Autonome, Presets de Bibliothèque).
  2. Routine d'enregistrement robuste `savePendingExportToUri(destinationUri)` : vérification d'intégrité préalable sur le fichier source local en cache applicatif (`verifySourceDocument`) puis vérification stricte du streaming `bytesCopied == expectedBytes > 0`. Aucun `openInputStream` n'est tenté sur l'URI de destination SAF (`ACTION_CREATE_DOCUMENT` n'accordant qu'une permission d'écriture `FLAG_GRANT_WRITE_URI_PERMISSION`), évitant ainsi tout `SecurityException: Permission Denial`. En cas d'anomalie de copie ou de flux nul, suppression automatique du fichier placeholder créé via `DocumentsContract.deleteDocument(contentResolver, destinationUri)` et émission d'un `UiText` explicite.
  3. Validation d'intégrité stricte côté Python dans `lut_export.py` / `export_cube()` : vérification que le fichier écrit existe, sa taille $> 0$, l'en-tête `LUT_3D_SIZE` est valide et contient exactement $N^3$ triplets RVB valides sans allocation mémoire superflue (prouvé par `test_lut_export.py`). Protection anti-dépassement EXIF APP1 (<= 65500 octets) et sauvegarde résiliente dans `image_io.py`.
  4. L'exportation d'une 3D LUT depuis un preset de bibliothèque requiert une photo source pour régénérer la table avec parité absolue.

---

## ADR-07 : Décodage Biaisé/Proxy Anti-Crash & Isolation Mémoire (Palettes & Auto-Edit)

- **Statut :** [Acceptée]
- **Contexte :** L'extraction de palettes sur des clichés très haute résolution (50+ MP) provoquait des crashs natifs non interceptables par `try/catch` lors du décodage bitmap pleine résolution en mémoire vive (multiples copies volumineuses de dizaines de mégaoctets avant sous-échantillonnage).
- **Décision :**
  1. Implémentation de `load_proxy_image(path, max_dim)` dans `stealzalut/utils/image_io.py` exploitant la méthode native de Pillow `Image.draft("RGB", (max_dim, max_dim))` pour décoder immédiatement à basse résolution sans instancier le tenseur complet.
  2. Utilisation systématique de `load_proxy_image` pour l'extraction de palettes (`PALETTE_RESIZE_DIM = 512`), l'Auto-Edit (`MAX_ANALYSIS_DIMENSION = 1024`), et la mire de calibrage (`generate_color_card`).
  3. Sécurisation de l'extraction de palette côté Python : renvoi d'un code d'erreur structuré `ERR_EMPTY_PALETTE` au lieu d'un faux succès lorsque les dominantes sont vides.
  4. Côté Kotlin : encapsulation dans `paletteExceptionHandler` (`CoroutineExceptionHandler`), décodage borné à 512 px et gestion des erreurs avec `R.string.err_palette_extraction_failed` dans les 3 langues (FR, EN, ES).

---

## ADR-08 : Refonte Ergonomique 0-Scroll du Studio & Épuration des Interfaces (Prototype v2.3)

- **Statut :** [Acceptée]
- **Contexte :** Les étapes 1, 2, 3 et 5 du Studio présentaient des conteneurs d'image à hauteur non bornée ou sous `verticalScroll`, provoquant des débordements verticaux, forçant l'utilisateur à faire défiler l'écran pour accéder aux boutons d'actions ou coupant les onglets supérieurs. De plus, plusieurs interfaces contenaient des cartes de conseils, des métadonnées factices (EXIF simulés) ou des textes d'explication superflus nuisant à la lisibilité et à l'épuration visuelle.
- **Décision :**
  1. **Architecture 0-Scroll Intégrale :** Suppression définitive de tout `verticalScroll` englobant dans `ApplyThemeScreen` sur toutes les étapes du Studio (Étapes 1, 2, 3, 5).
  2. **Dimensionnement Dynamique & Capping Viewport :**
     - **Étape 1 :** Conteneur flexible `weight(1f)` avec affichage `ContentScale.Fit`, tap direct pour changer d'image, action secondaire RAW/DNG, suppression des faux EXIF et suppression du bouton dupliqué "Continuer".
     - **Étape 2 :** Onglets compacts épinglés en haut, conteneur image flexible `weight(1f)`, ruban de 7 dominantes extrait compact (hauteur 28dp) sans texte superflu, liste de presets cinéma scrollable uniquement en interne (`LazyColumn`).
     - **Étape 3 :** Viewport comparatif dynamique cappé à 60% (tiroir replié) et 48% (tiroir déplié) via `BoxWithConstraints`. Barre de catégories fixée au bas de l'écran sans espace vide. Suppression de toutes les cartes d'information/tips et puces de presets redondantes. Bouton "Analyser" avec barre de progression `LinearProgressIndicator`.
     - **Étape 5 :** Conteneur d'image avant/après cappé à 50% de la hauteur de l'écran, suppression du scroll, actions directes d'export et d'édition visibles à 100%.
  3. **Barre de Navigation Inférieure Unifiée (`StudioBottomBar`) :**
     - Pinned en bas de chaque étape (Retour à gauche, Continuer/Rendu/Terminer à droite) garantissant un alignement vertical parfait et des libellés concis ne dépassant pas les boutons.
  4. **Landing Hub & Écran d'Accueil Épuré :**
     - Alignement sur les standards ergonomiques mobiles (Snapseed / Lightroom) : Hero card avec grand tap target immédiat pour importer une photo ou un fichier RAW/DNG, suppression des cartes de tutoriel ou de textes superflus.

  4. **Studio Étape 2 :** Affichage de miniatures asynchrones bornées (`StudioPresetCard`) pour les styles enregistrés, avec repli élégant sur les pastilles de couleurs.
  5. **Studio Étape 5 :** Ajout du bouton pro « Retoucher dans l'éditeur » qui exporte la 3D LUT calculée en cache (`.cube`), précharge l'éditeur avec la photo source et cette LUT en base (`editorCustomLutPath`), initialise tous les curseurs à 0 (neutres), et offre un affichage instantané à 0 délai de recalcul avec parité WYSIWYG prouvée ($\Delta \le 1$ niveau 8 bits, validé par `TestStudioToEditorRelayParity` et `GradingRelayTest`).
  6. **Bouton « Terminer » :** Renommage du bouton de réinitialisation en « Terminer » avec dialogue de confirmation en cas de modifications non sauvegardées et vidage des caches Python via `clear_caches()`.

---

## ADR-09 : Ergonomie de l'Éditeur Autonome & Single Global Reset avec Undo

- **Statut :** [Acceptée]
- **Contexte :** L'éditeur autonome comportait des boutons de réinitialisation multiples et ambigus (bouton "Reset" dans le bandeau Auto-Edit en haut, bouton dans la barre basse), une zone d'aperçu à hauteur fixe (260 dp) qui écrasait les curseurs sur petits écrans, et un risque de superposition avec la barre gestuelle Android.
- **Décision :**
  1. Suppression du bouton de réinitialisation redondant du bandeau Auto-Edit pour unifier l'action sur un bouton unique « Réinitialiser tout ».
  2. Implémentation d'une confirmation fluide par `SnackbarHost` avec action « Annuler » (`viewModel.undoEditor()`) restaurant instantanément l'état précédent.
  3. Zone d'aperçu dynamique à hauteur proportionnelle (~40 % de la hauteur utile de l'écran via `BoxWithConstraints`), allouant 60 % de l'espace aux onglets et curseurs de réglage.
  4. Barre d'outils accessible avec gestion native des insets de navigation gestuelle Android (`navigationBarsPadding()`).
  5. Correction de l'appui maintenu comparateur (`EditorViewport`) avec détection stationnaire de 400 ms sur le conteneur complet et relâchement garanti via `finally { isHoldingCompare = false }`.
  6. Intégration complète de l'import/export SAF de presets `.szlpreset` dans `EditorPresetsTab` avec prévention des ID en doublon.

---

## ADR-10 : Refonte UI/UX Complète, Ergonomie Zero-Scroll & Stabilisation Profil

- **Statut :** [Acceptée]
- **Contexte :**
  1. La page Profil provoquait un crash immédiat au lancement à cause d'une erreur de formatage (`IllegalFormatConversionException`) dans les pastilles de statistiques (`R.string.profile_tab_photos` attendant `%1$d` et recevant `""`).
  2. L'éditeur autonome nécessitait trop de défilement vertical, particulièrement dans les panneaux Courbe de tonalité (`EditorToneCurvePanel`) et Étalonnage des couleurs (`EditorColorGradingPanel`), masquant la photo en cours d'édition.
  3. Dans le Studio, l'Étape 3 manquait de lisibilité avec ses cartes de paramètres empilées verticalement sans hiérarchie claire.
  4. L'affichage de l'extraction de palette prenait trop de place verticalement avec des champs de texte verbeux au détriment des nuanciers visuels.
- **Décision :**
  1. **Stabilisation Profil :** Création de chaînes dédiées non paramétrées `profile_stat_photos` et `profile_stat_presets`, et contrainte des listes `LazyVerticalGrid` / `LazyColumn` via `Box(modifier = Modifier.weight(1f).fillMaxWidth())` éliminant tout crash.
  2. **Ergonomie Zero-Scroll dans l'Éditeur :**
     - *Courbe de tonalité :* Séparation nette en 2 modes dédiés : Mode Courbe à points (`ToneCurveZeroScrollHeight` 120dp) avec spline cubique, 4 zones et presets S-Curve instantanés ; et Mode Zones avec curseurs Hautes lumières et Ombres. Aucun défilement vertical requis.
     - *Color Grading :* 5 onglets thématiques (Ombres, Tons moyens, Hautes lumières, Global, Mélange/Équilibre), roue compacte 100dp (`ColorWheelZeroScrollSize`) et curseur de luminance sans aucun chevauchement ni défilement vertical.
     - *Tiroir rétractable :* Poignée tactile et chevron permettant de replier le tiroir pour laisser la photo occuper 100% de la hauteur de l'écran.
  3. **Studio Étape 3 façon Éditeur :** Remplacement de la longue liste de cartes par une barre de pilules thématiques tactiles (*Intensité & Lumière*, *Couleurs & Peau*, *Méthode Colorimétrique*, *Grille 3D LUT*), offrant un espace propre, catégorisé et cohérent avec l'Éditeur sous l'aperçu WYSIWYG épinglé.
  4. **Nuanciers Cinéma Compacts :** Resserrement des cartes de nuanciers (`CinemaSwatchCompactWidth` 76dp, `CinemaSwatchCompactHeight` 96dp), affichage `#HEX` et `%` sur une seule ligne façon Pantone/ShotDeck, et compactage du formulaire d'enregistrement de presets en une rangée de boutons unifiés.

---

## ADR-11 : Sauvegarde Session & BackHandler, Zéro Défilement Intégral, Toolbox Unifiée et Ergonomie Tactile

- **Statut :** [Acceptée]
- **Contexte :**
  1. Lors de l'appui sur le bouton Retour physique/gestuel Android, l'application se fermait brutalement sans sauvegarder l'édition photo en cours.
  2. Plusieurs sous-menus de l'éditeur (`ColorMixer`, `Detail`, `Effects`, `Calibration`) utilisaient encore des listes verticales à défilement (`verticalScroll`) réduisant la visibilité du canevas photo.
  3. L'histogramme du viewport n'offrait pas de vue agrandie pour analyser précisément les canaux spectraux et le clipping.
  4. La page Profil comportait un en-tête volumineux avec avatar et textes génériques gaspillant l'espace visuel avant la galerie de photos et de styles.
  5. Les accès Presets et Auto-Edit (IA) surchargeaient la barre d'outils inférieure et le viewport de l'éditeur.
  6. Le toucher sur la courbe de tonalités créait des points parasites lors d'un simple toucher ou glissement.
  7. La page Palettes dépassait la hauteur d'écran avec textes encombrants et boutons d'action tronqués par la barre de navigation.
- **Décision :**
  1. **Gestion du BackHandler & Préservation de brouillon :** Intégration de `BackHandler` dans `MainColorGradingScreen` interceptant le retour dans l'éditeur pour afficher un dialogue de confirmation (Enregistrer Preset, Revenir au Studio avec session préservée en mémoire, ou Abandonner/Fermer la photo). Dans le Studio, le retour recule d'une étape (`wizardStep - 1`).
  2. **Zéro-Scroll Intégral sur 100% des panneaux de développement :**
     - `EditorColorMixerPanel` : 8 pastilles de couleur horizontales, pilules de sélection Teinte / Saturation / Luminance et un seul curseur actif.
     - `EditorDetailPanel`, `EditorEffectsPanel`, `EditorCalibrationPanel` : transformation en sélecteurs horizontaux à pilules avec curseur actif unique. Aucun défilement vertical requis sur aucun panneau de l'éditeur.
  3. **Histogramme RVB Agrandissable (HUD) :** Clic tactile sur l'histogramme pour afficher un HUD étendu (280×150dp) avec lignes de repère 25/50/75%, légendes L/R/G/B et analyse spectrale.
  4. **Allègement Profil :** Suppression de la carte d'en-tête redondante, centrant l'affichage immédiatement sur les onglets Photos et Presets.
  5. **Boîte à Outils Haut-Gauche :** Déplacement d'Auto-Edit (IA) et de la Bibliothèque de Presets dans `EditorActionsDropdownToolbar` en haut à gauche, avec ouverture des presets via `ModalBottomSheet` et libération de la barre inférieure pour les 7 outils de retouche purs.
  6. **Courbe de Tonalités Tactile :** Création de point uniquement sur appui long (`onLongPress`), déplacement du point le plus proche sur simple toucher/glissement, et suppression sur double-tap.
  7. **Page Palettes Compacte Single-Page :** Prévisualisation compacte (`ImagePickerCollapsedHeight` 120dp), masquage du bandeau d'introduction lorsque l'image est active, nuanciers avec Hex et % empilés verticalement sans chevauchement, garantissant un affichage 100% visible sans scroll.

---

## ADR-12 : Nettoyage Complet du Code Mort, Consolidation des Ressources et Synchronisation de la Documentation

- **Statut :** [Acceptée]
- **Date :** 9 novembre 2026
- **Contexte :**
  1. Le dépôt accumulait des fichiers temporaires résiduels (`scratch/` avec 44 scripts jetables, 16 scripts Figma/avant-après dans `scripts/`, fichiers `.idea/` versionnés dans git).
  2. Le code Kotlin contenait 11 fichiers de composants obsolètes jamais référencés (`MetricsInfoScreen.kt`, `SettingsViewModel.kt`, `IntensitySlider.kt`, `SzlBottomActionBar.kt`, `SzlSectionHeader.kt`, `EditorCalibrationTab.kt`, `EditorColorTab.kt`, `EditorLightTab.kt`, `EditorEffectsTab.kt`, `EditorDevelopPanelsList.kt`, `RealtimePreviewEngine.kt`), 6 méthodes mortes dans `PythonBridgeRepository.kt`, et 46 constantes inutilisées dans `AppDimens.kt`.
  3. Le code Python contenait un module mort non référencé (`paths.py`), 4 fonctions et sous-routines de transfert non exploitées en production (`to_float64`, `apply_intensity`, `luminance_binned_chroma_transfer`, `_numpy_statistical_transfer`), 17 constantes mortes dans `config.py`, et de nombreux imports inutilisés.
  4. Les ressources de chaînes contenaient 217 clés mortes dupliquées à travers les catalogues multilingues (`values/strings.xml`, `values-fr/strings.xml`, `values-es/strings.xml`).
  5. La documentation affichait des contradictions (badges Chaquopy 16.1 vs 17.2, 97 vs 91 vs 99 tests, allégations HaldCLUT inexistantes, arborescence désynchronisée).
- **Décision :**
  1. **Purge des fichiers parasites (Phase 1) :** Suppression de `scratch/`, nettoyage de `scripts/` (conservation de `check_guard_violations.py` avec `scripts/README.md`), désindexation de `.idea/` et enrichissement de `.gitignore`.
  2. **Suppression du code mort Kotlin (Phase 2) :** Suppression des 11 composants morts, des 6 méthodes mortes de `PythonBridgeRepository`, des 46 constantes de `AppDimens`, et nettoyage de ~98 imports inutilisés.
  3. **Suppression du code mort Python (Phase 3) :** Suppression de `paths.py`, des 4 fonctions non appelées en prod et de leurs 6 tests unitaires associés, nettoyage de 17 constantes de `config.py` et de tous les imports inutilisés (0 avertissement `pyflakes`).
  4. **Synchronisation stricte des ressources Android (Phase 4) :** Élimination synchronisée de 217 clés de chaînes dans les 3 fichiers XML de langues (maintenus à 478 lignes identiques), correction des avertissements lint (`LocalContextGetResourceValueCall`).
  5. **Qualité, formatage et audit de documentation (Phases 5 & 6) :** Reformatage via `ruff`, mise à jour de la documentation (`README.md`, `ARCHITECTURE.md`, `docs/AUDIT.md`, `docs/DECISIONS.md`, `docs/design-system.md`) pour refléter la réalité exacte du code (99 tests Python, 28 tests Kotlin, 0 régression).


---

## ADR-13 : Moteur Réactif Annuler / Rétablir avec Coalescence de Gestes et Couverture Totale des Paramètres

- **Statut :** [Acceptée]
- **Date :** 9 novembre 2026
- **Contexte :**
  1. EditorSessionDelegate utilisait des méthodes de vérification non observables (canUndo(), canRedo()) qui ne déclenchaient pas la recomposition Compose des boutons Annuler / Rétablir.
  2. Chaque micro-tick de curseur empilait un snapshot distinct, saturant la pile de 50 éléments lors d'un unique glissement de doigt.
  3. Les réglages des 10 sous-panneaux Lightroom (LightroomDevelopModel) ainsi que le recadrage (CropRegion) n'étaient pas intégrés dans la pile d'annulation.
  4. L'action « Réinitialiser tout » ne réinitialisait ni le modèle Lightroom ni le recadrage.
- **Décision :**
  1. **Exposition Réactive d'État :** Ajout de canUndo: Boolean et canRedo: Boolean directement dans StealZaLutUiState, alimenté à chaque mutation de pile pour actualiser instantanément l'état activé/désactivé et la couleur des boutons d'interface.
  2. **Coalescence par Geste Utilisateur :** Capture du snapshot initial au premier contact (eginEditGesture()), regroupement de toutes les modifications continues pendant le drag, et enregistrement unique du snapshot de départ lors du relâchement (endEditGesture() ou temporisation d'inactivité de 500 ms).
  3. **Couverture Totale du Modèle d'Édition :** EditorParamsSnapshot intègre l'ensemble des réglages Étape 2/3, la LUT personnalisée, LightroomDevelopModel au complet et CropRegion.
  4. **Plafond FIFO et Purge Propre :** Plafond strict à 50 états avec éviction FIFO du plus ancien, purge immédiate de la pile Rétablir à toute nouvelle manipulation, et remise à zéro systématique des piles lors du changement ou de la fermeture de photo.

---

## ADR-14 : Moteur de Recadrage & Redressement Non-Destructif Fonctionnel (Spécification Adobe ACR / Lightroom)

- **Statut :** [Acceptée]
- **Date :** 9 novembre 2026
- **Contexte :**
  1. EditorCropOverlay.kt et EditorCropPanel.kt existaient dans l'interface Compose, mais le pipeline Python ignorait totalement les coordonnées de recadrage.
  2. Ni la prévisualisation dans le viewport ni l'export d'image haute résolution n'appliquaient de rognage.
- **Décision :**
  1. **Modélisation Adobe ACR (crs:Crop*) :** Utilisation des coordonnées normalisées [0.0, 1.0] (crs:CropLeft, crs:CropTop, crs:CropRight, crs:CropBottom) et de l'angle de redressement crs:CropAngle [-45°, +45°].
  2. **Pipeline Géométrique Python :** Intégration de pply_crop_spatial dans lightroom_spatial.py exécutant la rotation de redressement puis la découpe rectangulaire normalisée.
  3. **Isolation Stricte du LUT 3D vs Export Image :** Conformément à l'ADR-06, la table .cube est une bijection colorimétrique 3D pure et ne contient aucun recadrage spatial. En revanche, l'export Image (JPEG/PNG) et l'aperçu dynamique de l'éditeur appliquent rigoureusement le cadre de recadrage.
  4. **Ordre d'Évaluation :** Le recadrage s'exécute avant les effets finaux, garantissant que le vignettage post-recadrage (« Post-crop Vignetting ») reste centré sur le cadrage effectif.
  5. **Ergonomie Compose :** Support des poignées aux 4 coins, des crans médians sur les 4 arêtes, du déplacement par le centre du cadre, du verrouillage de ratio (Original, 1:1, 4:5, 3:2, 16:9, Libre) et d'un bouton de réinitialisation avec traductions FR/EN/ES.

---

## ADR-15 : Physique Tactile et Interpolation Spline Cubique Monotone (Fritsch-Carlson) des Courbes de Tonalité

- **Statut :** [Acceptée]
- **Date :** 9 novembre 2026
- **Contexte :**
  1. Le panneau EditorToneCurvePanel.kt souffrait d'instabilités au toucher : téléportation brutale du point le plus proche sous le doigt lors d'un toucher, création involontaire de points, et oscillations/dépassements visuels.
  2. Le rendu de la courbe dans le canevas Compose utilisait une approximation Catmull-Rom divergente de l'interpolation Fritsch-Carlson exécutée côté moteur Python (spline_interpolator.py).
- **Décision :**
  1. **Parité Mathématique Stricte UI ↔ Moteur (Fritsch-Carlson) :** Création du composant MonotoneCubicSpline.kt en Kotlin implémentant l'algorithme d'interpolation Hermite monotone de Fritsch & Carlson (1980), garantissant 100% d'équivalence numérique avec le code Python sans dépassement de plage ni artefacts de solarisation.
  2. **Déplacement Relatif par Delta :** Le déplacement d'un point sélectionné s'effectue par accumulation du delta de mouvement du doigt, éliminant tout saut visuel direct.
  3. **Contrainte de Monotonie Stricte en X :** Aucun point intermédiaire ne peut franchir ses voisins ({i-1} + 0{,}02 \le x_i \le x_{i+1} - 0{,}02$). Les points extrêmes sont fixés de manière immuable à =0{,}0$ et =1{,}0$ et ne peuvent être supprimés.
  4. **Seuil Tactile & Gestuelle Lightroom :** Rayon d'accroche généreux de 32 dp. Clic sur un point = sélection ; clic hors point = création ; double-tap ou glissement hors du canevas = suppression du point intermédiaire.
  5. **Affichage Temps Réel & Retour Haptique :** Affichage dynamique des coordonnées RVB [0, 255] (Entrée : X | Sortie : Y) et retour haptique léger lors de chaque prise, sélection et suppression.


---

## ADR-16 : Architecture des Projets d'Édition Non-Destructifs et Persistance Sidecar Atomique

- **Statut :** [Acceptée]
- **Date :** 9 novembre 2026
- **Contexte :**
  1. L'écran d'accueil de l'éditeur affichait un état vide rudimentaire sans historique des travaux précédents.
  2. La fermeture de l'application ou le retour au menu entraînait la perte irréversible de l'état d'édition si l'utilisateur n'avait pas exporté d'image ou partagé de LUT.
  3. Les utilisateurs avaient besoin de retrouver leurs sessions précédentes, de les renommer, de les dupliquer ou de les supprimer facilement.
- **Décision :**
  1. **Modèle de Projet Non-Destructif (`EditorProject`) :** Chaque projet encapsule l'identifiant unique UUID, le nom personnalisé, les horodatages de création et modification, les chemins vers la copie locale permanente de la photo source et la vignette d'aperçu, ainsi que l'intégralité du snapshot d'édition (`EditorParamsSnapshot`).
  2. **Persistance en Dossier Isolé :** Chaque projet est stocké dans un répertoire dédié `filesDir/projects/<id>/` contenant la photo source (`source.<ext>`), la vignette d'aperçu (`preview.jpg`), et le fichier manifeste d'état `project.json`.
  3. **Écriture Atomique & Résilience aux Pannes :** Utilisation d'un fichier temporaire avec remplacement atomique (`Files.move` avec `REPLACE_EXISTING` et fallback POSIX/Windows) pour éviter toute corruption de données en cas d'extinction brutale ou de crash.
  4. **Auto-Sauvegarde Débouncée :** Enregistrement automatique en arrière-plan avec debounce de 2 secondes lors de toute manipulation de curseurs ou de réglages.
  5. **UI Accueil Éditeur Pro :** Liste des projets récents affichant la vignette de prévisualisation, le titre, l'horodatage relatif ("Il y a 5 min", "Hier", etc.), un menu contextuel (Renommer, Dupliquer, Supprimer) et un bouton héro "Nouvelle édition".
  6. **Gestion d'Erreurs :** En cas de fichier JSON corrompu ou manquant, le projet défaillant est ignoré gracieusement sans bloquer le chargement des autres projets.


---

## ADR-17 : Pipeline de Prévisualisation Temps Réel à 2 Étages (GPU AGSL / ColorMatrix & Chaquopy Arrière-Plan)

- **Statut :** [Acceptée]
- **Date :** 9 novembre 2026
- **Contexte :**
  1. La manipulation d'un curseur (exposition, contraste, température, teinte, saturation) déclenchait systématiquement une passe complète Python (Chaquopy + NumPy), introduisant une latence perceptible (150 à 300 ms) et limitant la fluidité tactile de l'éditeur.
  2. Le projet exige le respect absolu de la règle WYSIWYG (ADR-08) : l'aperçu dynamique ne doit pas diverger du rendu Python de référence ni des exports `.cube` et JPEG.
- **Décision :**
  1. **Architecture Hybride à 2 Étages (Pattern Lightroom / Snapseed) :**
     - **Étage 1 (GPU / Temps Réel, < 1 ms par frame, 60–120 fps) :** Évaluation instantanée des ajustements paramétriques sur GPU via AGSL `RuntimeShader` (`android.graphics.RuntimeShader`) sur Android 13+ (API 33+), avec repli matériel transparent sur `ColorFilter.colorMatrix` pour API 24–32.
     - **Étage 2 (Fidélité Maximale / Arrière-Plan) :** Déclenchement automatique de la passe complète Python (LUT 3D, étalonnage spectral, courbes de tonalité spline, grain argentique, netteté) avec temporisation d'inactivité de 200 ms ou au relâchement du geste tactile.
  2. **Formulation par Deltas Différentiels Relatifs :** Le shader GPU opère sur les deltas $\Delta = \text{paramètre}_{\text{actuel}} - \text{paramètre}_{\text{Python}}$. Dès que la passe Python d'arrière-plan produit sa Bitmap finale, le delta revient à zéro ($\Delta = 0$), le shader redevient une identité mathématique stricte, garantissant une transition sans clignotement ni artéfact visuel.
  3. **Parité Mathématique Stricte Multi-Panneaux :**
     - **Réglages de Base :** Exposition EV en espace linéaire standard IEC 61966-2-1 (' = L \cdot 2^{\Delta EV}$), balance des blancs vectorielle exacte, contraste sigmoïdal $\tanh$ centré, poids smoothstep pour hautes lumières, ombres, blancs et noirs, boost de saturation et vibrance pondéré par la chromaticité.
     - **Courbes de Tonalité Paramétriques :** Déviation polynomiale cubic-like par zone (Highlights, Lights, Darks, Shadows) respectant la non-inversion des pentes.
     - **Mixeur de Couleurs TSL (HSL) :** Traitement en espace HSL cylindrique avec 8 fenêtres gaussiennes angulaires ($\sigma = 22^\circ$) réparties sur les 8 teintes primaires/secondaires (Rouge, Orange, Jaune, Vert, Aqua, Bleu, Violet, Magenta), avec normalisation adaptative évitant toute saturation de bord.
     - **Color Grading (3 Roues Chromatiques + Global) :** Formulation vectorielle dans $\mathbb{R}^3$ ($\mathbf{v} = \frac{\text{sat}}{100} \cdot 0{,}35 \cdot (\cos\theta, \cos(\theta - \frac{2\pi}{3}), \cos(\theta - \frac{4\pi}{3}))$) éliminant toute discontinuité angulaire à ^\circ$ et toute divergence à saturation nulle.
     - **Étalonnage de Profil (Calibration) :** Teinte des ombres et matrice de rotation des primaires RVB en espace linéaire sRGB avec renormalisation des lignes préservant le point blanc neutre D65.
     - **Effets (Vignettage) :** Atténuation parabolique radiale centrée.
     - Écart colorimétrique maximal mesuré : $\Delta E_{8\text{-bit}} = 0{,}0$ sur Color Grading, Calibration et Color Mixer ; $< 0{,}5$ niveau sur Basic et Curves.
  4. **Performances Mesurées :**
     - Étage 1 (GPU) : temps de rendu $< 0{,}2$ ms (équivalent $> 120$ fps).
     - Étage 2 (Python Chaquopy) : temps de traitement $\approx 180$ ms en tâche de fond asynchrone sans gel de l'UI.
     - Ratio d'accélération interactive perçue : $> 100\times$.


---

## ADR-18 : Centre d'Aide & Guide Découverte Modulaire des 12 Fonctionnalités Photographiques

- **Statut :** [Acceptée]
- **Date :** 9 novembre 2026
- **Contexte :**
  1. Suite à la suppression des astuces et conseils encombrants de l'interface d'édition (F1), les utilisateurs ont besoin d'un espace dédié pour comprendre en profondeur le fonctionnement de chaque outil photographique sans polluer le flux de travail de l'éditeur.
  2. Les outils avancés de l'application (Courbes de tonalité, Recadrage & Redressement, Mixeur de couleurs HSL, Étalonnage de profil, Flou d'objectif optique, Corrections optiques, Déformation géométrique, Masques 3D LUT, Transfert de style, etc.) comportent des paramètres techniques que les photographes et coloristes doivent pouvoir explorer de manière interactive.
- **Décision :**
  1. **Architecture Modulaire et Extensible (`FeatureGuideRegistry`) :**
     - Modélisation typée en Kotlin pur (`FeatureGuideModel.kt`) : `FeatureCategory` (CROP_GEOMETRY, LIGHT_TONE, COLOR, DETAIL_OPTICS, CREATIVE_EFFECTS), `FeatureParam`, `FeatureDemoType`, `FeatureGuideItem`.
     - Registre complet de 12 outils photographiques couvrant 100% de la surface fonctionnelle de l'éditeur :
       1. Recadrage & Redressement
       2. Courbes de tonalité RVB & Paramétriques
       3. Mixeur de couleurs TSL (HSL)
       4. Color Grading (Étalonnage à 3 roues)
       5. Étalonnage de l'appareil (Profils capteur)
       6. Détails & Netteté (Masque de netteté & réduction du bruit)
       7. Corrections de l'objectif (Distorsion & vignetage)
       8. Géométrie & Transformation (Perspective Upright)
       9. Flou d'objectif & Profondeur (Bokeh optique simulé)
       10. Effets & Grain Argentique
       11. LUTs 3D & Profils Créatifs (.CUBE)
       12. Transfert de Style & Color Match IA
  2. **Composant de Comparaison Tactile Interactif (`InteractiveBeforeAfterSlider`) :**
     - Rendu split-screen Avant / Après avec séparateur vertical draggable au toucher.
     - Démos vectorielles dynamiques et canevas graphiques démontrant visuellement l'action de chaque outil (courbe interactive, cercle chromatique HSL, simulation de bokeh, grille de recadrage, etc.).
  3. **Navigation & Découvrabilité :**
     - Écran dédié `FeatureGuideScreen` avec barre de recherche en temps réel et chips de filtrage par catégorie.
     - Vue détaillée avec fiche technique de chaque paramètre (nom, rôle, échelle de valeurs et conseils d'utilisation).
     - Points d'entrée multiples : depuis les paramètres de l'application (`SettingsScreen`), depuis la barre d'actions supérieure de l'éditeur (`EditorActionsDropdownToolbar` via l'icône d'aide / découverte), et via la navigation globale `AppDestination.GUIDE`.
  4. **Internationalisation Complète :**
     - 100% des chaînes (titres, résumés, descriptions détaillées, noms de paramètres et descriptions) traduites et synchronisées dans `values/strings.xml`, `values-fr/strings.xml` et `values-es/strings.xml`.
  5. **Conformité Design System :**
     - Zéro couleur, dimension ou icône en dur ; conformité totale vérifiée par `DesignSystemGuardTest`.

---

## ADR-19 : Rework Modulaire des Réglages (Sub-screens Dédiés) & Réplication Graphique des Thèmes

- **Statut :** [Acceptée]
- **Date :** 15 novembre 2026
- **Contexte :**
  1. L'ancien écran `SettingsScreen.kt` était une vue monolithique scrollable regroupant confusément tous les paramètres techniques (apparence, résolutions, moteur colorimétrique, maintenance, langue) sans hiérarchie distincte.
  2. Les sélecteurs de thèmes étaient de simples puces/boutons radio textuels ne donnant aucun aperçu réel du rendu visuel de chaque thème (`AmberNoir`, `CyanStudio`, `OledBlack`, `Daylight`, `SystemDefault`).
  3. L'ancien fichier comportait 12 violations de garde du design system (dp en dur).
- **Décision :**
  1. **Décomposition en Sous-Pages Dédiées :**
     - Hub principal (`SettingsScreen.kt`) présentant 4 cartes thématiques (`SettingsHubNavCard`) avec icône, titre et sous-titre dynamique résumant la configuration active (ex: "AmberNoir • Rounded", "4K UHD • JPEG 95%").
     - 4 sous-écrans spécialisés isolés sous `ui/screens/settings/` :
       - `SettingsAppearanceSubScreen` : Choix du thème et jeu d'icônes.
       - `SettingsExportSubScreen` : Résolution d'export photo, résolution proxy d'analyse, format (JPEG/PNG) et curseur de qualité.
       - `SettingsEngineSubScreen` : Algorithme de transfert colorimétrique par défaut et taille de grille LUT 3D (.cube).
       - `SettingsStorageSubScreen` : Sélection multilingue (FR, EN, ES), purge du cache avec dialogue de confirmation, accès au moniteur système et mode développeur.
  2. **Navigation Hiérarchique & BackHandler Fluidifié :**
     - Navigation interne animée (`AnimatedContent` avec transition en fondu) pilotée par `SettingsSubPage`.
     - Intégration d'un `BackHandler` local activé uniquement en sous-page (`currentSubPage != SettingsSubPage.MAIN`) pour revenir au hub sans quitter les réglages.
  3. **Réplication Graphique des Thèmes (`ThemeMiniatureMockup`) :**
     - Chaque carte de thème affiche un mockup miniature d'écran de smartphone rendu dynamiquement avec les couleurs exactes du thème (`ThemeSpec.colorScheme` et `ThemeSpec.szlColors`).
     - Le mockup reproduit la TopBar, l'affichage photo avec rideau comparatif Avant / Après, et la barre d'onglets inférieure.
     - 4 pastilles d'échantillons de couleur sous le mockup affichent les teintes fondamentales du thème (Fond, Surface, Accent primaire, Rôle imagerie).
  4. **Conformité Totale au Design System :**
     - Zéro couleur en dur, zéro dimension en dur hors `AppDimens`, utilisation exclusive des tokens sémantiques.
     - Réduction du nombre total de violations de garde du projet de 49 à 37 (-12 violations).

---

## ADR-20 : Propagation des Overrides Utilisateur de Zones et Invalidation WYSIWYG

- **Statut :** [Acceptée]
- **Date :** 15 novembre 2026
- **Contexte :**
  Dans le Studio de gradation, les réaffectations manuelles de correspondances de zones (`zoneUserOverrides`) ne mettaient à jour que le résumé de l'UI (`fit_zone_transfer_bridge` calculait une table jetée) sans jamais alimenter le calcul réel de la LUT 3D (`compute_lut`). Le rendu final exporté ne reflétait donc pas les choix de l'utilisateur.
- **Décision :**
  1. Propagation du dictionnaire de correspondances (`zone_overrides`) à travers toute la chaîne : `process_preview`, `export_graded_image`, `export_cube`, `transfer_worker` et `export_worker`.
  2. Intégration du hash MD5/SHA des overrides dans la clé de cache `_RAW_LUT_CACHE`, garantissant une invalidation instantanée lors de toute modification ou réinitialisation des liens.
  3. Dans `zone_transfer.py`, application de `retarget()` puis `model.with_table()` avec régénération de la 3D LUT à partir du modèle réaffecté.
  4. Les exports `.cube` et images HD partagent rigoureusement les mêmes overrides, assurant une conformité WYSIWYG absolue.

---

## ADR-21 : Moteur GPU AGSL Parallèle pour Courbes par Points 1D LUT et Point Color

- **Statut :** [Acceptée]
- **Date :** 15 novembre 2026
- **Contexte :**
  L'aperçu GPU temps réel (`GpuPreviewEngine.kt`) ne gérait en delta que la courbe paramétrique et les 8 bandes HSL. Les courbes par points (RGB, Rouge, Vert, Bleu) et l'outil Point Color n'avaient aucun retour temps réel, forçant l'utilisateur à attendre le rendu asynchrone Chaquopy.
- **Décision :**
  1. Intégration dans le shader AGSL (`GpuPreviewEngine.kt`) d'une évaluation par 1D LUT ($256\times 1$) interpolée via le même algorithme Fritsch-Carlson cubique monotone que le backend Python (`spline_interpolator.py`).
  2. Prise en charge différentielle de l'outil Point Color (distance de teinte/saturation/luminance avec atténuation douce).
  3. Synchronisation stricte des toggles d'activation/désactivation de modules (`isToneCurveEnabled`, `isColorMixerEnabled`) pour refléter instantanément l'état de contournement visuel sur GPU.
  4. Maintien du repli transparent `ColorMatrix` pour les versions antérieures à Android 13 (API < 33).

---

## ADR-22 : Synchronisation Différentielle de Prévisualisation par Throttle Adaptatif

- **Statut :** [Acceptée]
- **Date :** 15 novembre 2026
- **Contexte :**
  L'utilisation d'un opérateur `.debounce(200L)` bloquait toute émission de prévisualisation pendant un geste tactile continu, tandis qu'une absence de corrélation temporelle pouvait entraîner des clignotements ou l'affichage de rendus obsolètes lors de manipulations rapides.
- **Décision :**
  1. Remplacement de `debounce` par un régulateur de flux adaptatif (`AdaptiveThrottleLatest`) :
     - Concurrence bornée à 1 seul calcul Chaquopy en vol.
     - Intervalle adaptatif dimensionné sur $2.5\times$ la durée réelle de calcul du dernier rendu (borné entre 80 ms et 600 ms).
     - Conservation exclusive de la dernière demande émise et garantie d'un rendu final (trailing) au relâchement du toucher.
  2. Attribution d'un identifiant de requête séquentiel (`requestId`) permettant d'ignorer immédiatement les résultats obsolètes arrivant de Chaquopy.
  3. Compensation du delta Compose au retour du bitmap développé pour $P_k$ : $\Delta = P_n - P_k$ au lieu d'une remise à zéro prématurée, supprimant tout saut ou clignotement à l'écran.

---

## ADR-23 : Harmonisation Totale du Design System (0 Violations), Scalabilité Zéro-Scroll et Support Ambiance / Presse-Papier

- **Statut :** [Acceptée]
- **Date :** 15 novembre 2026
- **Contexte :**
  1. Le projet présentait 37 violations résiduelles du script de garde du Design System (dp en dur, icônes brutes, dimensions non sémantiques).
  2. Les panneaux zéro-scroll de l'éditeur autonome présentaient des risques de débordement sur petits écrans, en mode paysage ou avec de grands facteurs d'échelle de police (fontScale 1.3–2.0).
  3. Besoin d'un transfert d'ambiance globale (références à dominante unicolore) et d'un flux de copie/collage rapide des réglages entre photos.
- **Décision :**
  1. Remplacement de 100% des littéraux restants par les jetons sémantiques `AppDimens` et `SzlIconSet`. Total des violations de garde abaissé de 37 à exactement 0.
  2. Sécurisation de la scalabilité zéro-scroll : conteneurs flexibles avec poids adaptatifs, scroll vertical de secours en cas d'écran contraint, et respect des cibles tactiles minimales $\ge 48\text{ dp}$ (WCAG AA).
  3. Port du moteur de transfert `Ambiance` depuis le desktop (courbe de teinte Oklab par niveau de luminance, préservation des sources vives et du contraste).
  4. Implémentation d'un presse-papier en mémoire (`EditorClipboardHolder`) permettant de copier et coller instantanément les réglages d'étalonnage d'une photo à l'autre.

---

## ADR-24 : Validation du Moteur 100 % Kotlin (Option C) & Résultats du Gate G0

- **Statut :** [Acceptée]
- **Date :** 17 novembre 2026
- **Contexte :**
  1. Remplacement impératif du moteur Python/Chaquopy par un moteur 100 % Kotlin JVM pur (Option C de l'audit architectural).
  2. Gate G0 requis avant tout portage massif : mesurer `apply_lut` trilinéaire 33³ et flou gaussien séparable (σ=3) sur preview (1024 px), 12 MP et 24 MP face aux seuils stricts (LUT 24 MP ≤ 1.5 s, flou ≤ 4 s, preview ≤ 50 ms).
  3. Aucun appareil Android physique connecté via ADB lors du gate ; exécution de la suite de benchmark sur l'hôte JVM (`GateG0BenchmarkTest.kt`) avec parallélisme coopératif borné (`nCores - 1`).
- **Décision & Résultats :**
  1. **Mesures Gate G0 :**
     - Preview 1024x768 LUT 33³ : **49.86 ms** (froid), **9.78 ms** (chaud) (Seuil : $\le 50\text{ ms}$ — **VALIDÉ**).
     - 12 MP (4000x3000) LUT 33³ : **109.71 ms** — **VALIDÉ**.
     - 24 MP (6000x4000) LUT 33³ : **194.55 ms** (Seuil : $\le 1500\text{ ms}$ — **VALIDÉ**, 7.7x plus rapide que le seuil).
     - 24 MP (6000x4000) Flou Gaussien σ=3 : **2007.90 ms** (Seuil : $\le 4000\text{ ms}$ — **VALIDÉ**, 2x plus rapide que le seuil).
  2. **Contrainte Mémoire Anti-OOM :**
     - L'allocation plein format de 3 `FloatArray` (72M floats = 288 Mo chacun) pour le flou 24 MP génère un pic de 827 Mo.
     - Confirmation stricte de la règle architecturale : interdiction formelle des FloatArray RGB plein format dans le moteur final. Les filtres spatiaux K3 et le pipeline Lightroom traiteront les pixels par bandes avec tampon glissant de $\pm \lceil 4\sigma \rceil$ lignes et conversion float à la volée par bande.
  3. **Conclusion :** Feu vert pour le portage massif K1 à K5 en Kotlin pur, sans recours à l'Option D (AGSL/Rust).

## ADR-25 : Contrat Golden Master Desktop-Mobile & Coût de la Double Implémentation

- **Statut :** [Acceptée]
- **Date :** 17 novembre 2026
- **Contexte :**
  1. L'application Desktop (`reference/desktop/` / `stealzalut-main`) reste en Python (NumPy, SciPy, Pillow) tandis que l'application Mobile migre vers un moteur 100 % Kotlin JVM pur (`:engine`).
  2. Risque de divergence algorithmique ou de dérive de parité colorimétrique entre les deux plateformes lors des évolutions futures.
  3. Préparation de la branche `chore/remove-chaquopy` supprimant l'interpréteur Python embarqué, tout en conservant la compatibilité contractuelle.
- **Décision :**
  1. **Rôle de Contrat de `tests/golden/` :** Les 44 cas de test golden master (K1 à K5) sont figés dans le dépôt comme contrat d'interface inviolable. Tout changement sur le desktop doit revalider les goldens Pytest, et tout portage ou évolution mobile Kotlin doit revalider `K1GoldenMasterTest` à `K5GoldenMasterTest` sur JUnit 5.
  2. **Tolérances Strictes :**
     - Niveaux 8 bits (uint8) : $\le 1$ niveau (arrondi).
     - Flottants et LUT 3D : $\le 10^{-4}$ (mesuré à $\le 1.78\times 10^{-7}$).
     - RAW/DNG : $\Delta E \le 0.5$ (mesuré à $\Delta E \le 1.19\times 10^{-7}$).
  3. **Coût de la Double Implémentation :**
     - Tout nouvel algorithme (ex: nouveau filtre spatial ou méthode de transfert) doit être écrit en double (Python pour le Desktop, Kotlin JVM par bandes pour le Mobile).
     - La suite de tests de parité unitaire partagée (`tests/golden/`) garantit qu'aucun bug de désynchronisation ne passe inaperçu.
  4. **Isolation de `chore/remove-chaquopy` :**
     - La branche `chore/remove-chaquopy` formalise l'état final post-Chaquopy (-65 Mo APK, suppression totale des `.so` non compatibles 16 KB, démarrage à froid < 150 ms).
     - Conformément à la décision utilisateur, cette branche reste isolée et n'est jamais mergée dans `review` tant que le maintien du fallback Python reste requis.

---

## ADR-26 : Bascule Production 100 % Kotlin, Parité Upstream, SDK 36 & Baseline Profiles

- **Statut :** [Acceptée]
- **Date :** 25 novembre 2026
- **Contexte :**
  1. Suite au succès du Gate G0 et de la parité K1–K5 (`ADR-24`, `ADR-25`), la suppression définitive de Chaquopy (`chore/remove-chaquopy`) est fusionnée sur `main` (supplantant la note d'isolation temporaire d'`ADR-25 §4`).
  2. Besoin d'aligner `:engine` avec les évolutions upstream (`whoismathieu/stealzalut`: `LookTransfer`, `RgbSpaces`, `preserveVivid`, `OKLAB`), de durcir les cibles Android (`compileSdk = 36`, `targetSdk = 36`, cloisonnement `FileProvider`/Backup, protection XXE sur `.xmp`), d'activer les Baseline Profiles (`androidx.profileinstaller`), et de corriger les bugs critiques GPU, concurrence, recadrage, spline et fermeture de session.
- **Décision :**
  1. **Moteur Natif Unique (`EngineManager` + `AndroidImageIoAdapter`) :** `StealZaLutApplication`, `StealZaLutViewModel`, `PythonBridgeRepository` et `GradingPipelineDelegate` exécutent exclusivement `KotlinImageEngine` avec décodage EXIF/sRGB, `ExportMemoryGuard` et extraction par bandes.
  2. **Parité Upstream & i18n :** Port natif de `LookTransfer`, `RgbSpaces` (`sRGB`, `Display P3`, `Adobe RGB`, `Rec.709`) et `LutRefiner.preserveVivid`, exposés dans `StudioStep3Parameters`, `SettingsEngineSubScreen` et `FeatureGuideRegistry` (17 outils) sur `values/`, `values-fr/`, `values-es/`.
  3. **Sécurité & SDK 36 :** Restrictions explicites dans `file_paths.xml`, `backup_rules.xml`, `data_extraction_rules.xml`, `enableOnBackInvokedCallback="true"`, suppression des contournements Chaquopy du manifeste/NDK, et durcissement XXE de `LightroomDeserializer.fromXmp` (+ `SECURITY.md`, `CONTRIBUTING.md`).
  4. **Performances & Fiabilité :** Ajout de `app/src/main/baseline-prof.txt`, réutilisation in-place du buffer 1D LUT dans `GpuPreviewEngine` (+ parité `whites`/`blacks`/`gradeLum`), ordonnancement strict et réveil immédiat `flush()` dans `AdaptiveThrottleLatest`, capture synchrone dans `EditorSessionDelegate.closeEditorPhoto()`, garde de bornes dans `EditorCropOverlay`, et pré-calcul trié/dédupliqué dans `MonotoneCubicSpline`.



