# MPS2 — Project Conventions

MPS2 is a PS2 emulator forked from ARMSX2 (PCSX2 + ARM), focused on a GameHub-style
UI and broad Android/iOS hardware support. See `ROADMAP.md` for the plan.

## Layout (repo root = MPS2 project root, flat — no nested folder)
- `platforms/android/` — Android app (Kotlin + Jetpack Compose, Material 3)
- `platforms/ios/` — iOS port (future work)
- `pcsx2/`, `common/` — emulation core (do not touch unless necessary)
- Vendored from ARMSX2/PCSX2 (GPLv3); upstream git links intentionally removed —
  this is a standalone repo, not a live fork.

## Build (Windows)
- Android Studio Hedgehog+; Android SDK with NDK `28.2.13676358`, CMake `3.31.6`
  (3.22.1 fails to configure spirv-tools).
- JDK: use a real JDK (e.g. `C:/Program Files/Java/jdk-21.0.11`) — the VS Code
  redhat.java extension JRE lacks `jlink` and breaks `:app:compile*JavaWithJavac`.
  Export both `JAVA_HOME` and pass `-Dorg.gradle.java.home=...` (daemon reuse).
- First-time native deps: `git submodule update --init --recursive`, then
  `python app/src/main/cpp/3rdparty/shaderc/utils/git-sync-deps`
  (from `platforms/android/`) — shaderc's SPIRV-Tools/glslang are NOT submodules.
- Build: `cd platforms/android && ./gradlew :app:assembleGithubDebug`
  (flavors: `github`, `play`; arm64-v8a only, minSdk 26).
- Fast Kotlin-only check: `:app:compileGithubDebugKotlin`.

## Code conventions
- UI is Kotlin + Compose; navigation is hand-rolled (`navigation/AppRoute.kt`,
  `UiNavigator`) — no Navigation component. Single activity (`Main`).
- New user-visible strings go in `i18n/I18n.kt` (English defaults; locale JSONs fall back).
- Reuse `ui/common/` components (`SectionTitle`, `GameCoverArt`, `ControllerFocus`).
- Do not add dependencies without checking `gradle/libs.versions.toml` first.
- Keep emulation-core diffs minimal; our work targets the Android UI/hardware layers.

## Environment warnings
- The I: drive has bad sectors (as of 2026-07): mirror modified sources to
  `C:/armsx2-backup/` after edits; if Gradle caches corrupt, delete `app/build`,
  `app/.cxx` and retry; `--project-cache-dir C:/Users/<user>/.gradle-mps2-project-cache`
  is the fallback.
