# Contributing to StealZaLUT Mobile

## Architecture & Coding Rules
- Read [ARCHITECTURE.md](ARCHITECTURE.md), [CODING_STANDARDS.md](CODING_STANDARDS.md), [docs/design-system.md](docs/design-system.md), and [docs/DECISIONS.md](docs/DECISIONS.md) before modifying code.
- **Layering:** Keep UI Compose screens free of business logic and direct I/O; route state through `StealZaLutViewModel` delegates and domain operations through `PythonBridgeRepository` / `EngineManager` -> `:engine`.
- **Design System Zero-Literal Policy:** Never hardcode `.dp`, `.sp`, `Color(0x...)`, `Icons.*`, `FontFamily`, or raw UI strings inside `ui/screens/` or `ui/components/`. Always use `AppDimens`, `AppConstants`, `MaterialTheme.szlColors`, `MaterialTheme.icons`, and `stringResource(...)` synchronized across `values/`, `values-fr/`, and `values-es/`.
- **Hardware & Offline First:** Maintain 100% offline execution (`compileSdk = 36`, `targetSdk = 36`, pure Kotlin `:engine`). Do not introduce cloud CI workflows or remote telemetry.

## Commit Conventions
Use Conventional Commits with a clear scope:
- `feat(engine): ...`
- `feat(ui): ...`
- `fix(editor): ...`
- `sec(storage): ...`
- `perf(profile): ...`
- `docs(adr): ...`

## Mandatory Local Validation
Run both checks before submitting any change:
```bash
python3 scripts/check_guard_violations.py
./gradlew :engine:test :app:testDebugUnitTest --quiet
```
Zero violations in `check_guard_violations.py` and 100% passing `DesignSystemGuardTest`, `ThemeContrastTest`, `GpuPreviewParityTest`, and `SafExportIntegrationTest` are required.
