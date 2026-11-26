# Security Policy

## Scope & Threat Model
StealZaLUT Mobile is an **offline-first** Android image processing and 3D LUT application:
- Zero cloud telemetry, zero analytics SDKs, zero user accounts or tracking.
- All color grading, Oklab optimal transport, `.cube` generation, RAW/DNG decoding, and EXIF handling run 100% locally inside the pure Kotlin `:engine` and Android runtime.
- Optional read-only network access (`INTERNET`, `ACCESS_NETWORK_STATE`) is strictly scoped to the Explorer reference catalog (`UnsplashPhotoSource` & `RemoteR2CatalogSource`): remote reference images are streamed strictly in RAM at 512 px for LUT extraction and immediately recycled (zero disk persistence of third-party images), with automatic offline fallback to the local catalog.

## Local Hardening Guarantees
- **FileProvider Scoping:** [file_paths.xml](app/src/main/res/xml/file_paths.xml) exposes only dedicated subdirectories (`shared_luts/`, `stealzalut_exports/`, `exports_temp/`, `stealzalut_previews/`, `exports/`, `crash/`, `diagnostics/`, `szl_presets/`). Arbitrary internal `files/` or `cache/` roots are never shared.
- **Scoped Intent URI Validation:** `MainActivity.canReadImageUri` validates incoming `ACTION_EDIT` / `ACTION_SEND` URIs, rejecting `file://` URIs targeting internal app directories via canonical path checks and verifying read access via `ContentResolver`.
- **Backup & Device Transfer Isolation:** [backup_rules.xml](app/src/main/res/xml/backup_rules.xml) and [data_extraction_rules.xml](app/src/main/res/xml/data_extraction_rules.xml) back up preferences and user presets (`szl_presets/`) while excluding temporary exports, crash dumps, diagnostic logs, and cached media.
- **XML / XMP Hardening:** `LightroomDeserializer.fromXmp` enforces `XMLConstants.FEATURE_SECURE_PROCESSING`, `disallow-doctype-decl`, and disables external entity resolution to prevent XXE attacks when importing third-party `.xmp` presets.
- **Memory & Export Safety:** Large bitmap allocations are guarded by `ExportMemoryGuard` and `AndroidImageIoAdapter` banded RGB conversion.

## Reporting a Vulnerability
Do not open public issues with exploit payloads against user data. Report security findings privately to the repository maintainer with steps to reproduce and affected versions.
