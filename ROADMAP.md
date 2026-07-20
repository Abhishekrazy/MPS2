# MPS2 — PlayStation 2 Emulator Project Roadmap

**Vision:** A PS2 emulator forked from ARMSX2 (PCSX2 + ARM support) with a modern,
GameHub-style game-library UI, broad hardware support across Android and iOS devices,
and tuning for Mali, Exynos (Xclipse), Tensor (Pixel), and Apple A18-class silicon.

**Strategy:** Keep the ARMSX2/PCSX2 emulation core as-is. Our work happens in a
clean UI layer first; hardware/backend work comes later, gated behind device-specific
validation.

---

## Phase 0 — Foundation (current)
- [x] Baseline: ARMSX2 source vendored into this repo (flat layout, standalone git repo)
- [ ] Inventory the codebase: UI structure (Android app), emulator core, renderer
- [x] Verify baseline builds (debug APK builds green; see AGENTS.md for env gotchas)
- [x] Establish project conventions: `AGENTS.md` with build notes
- [x] UI tech: already Jetpack Compose M3 — restyle in place (no new module needed)

## Phase 1 — UI Layer (GameHub-style)
Goal: replace the launcher/library experience with a polished game-library UI.
- [ ] Design system: dark theme, cover-art grid, hero banner, typography, motion spec
- [x] **Library screen**: GameHub-style — hero spotlight banner ("Jump back in" / "Most played"),
      section headers, restyled cover grid, pill search, full gamepad navigation
- [x] **Game details screen**: hero art + scrim, Play button, play-time stats, per-game settings entry
- [ ] **Game scanner**: folder picker, ISO/CHD/CSO detection, metadata + cover fetch (local cache) — exists upstream, works as-is
- [ ] **Settings screens**: grouped (Graphics / Audio / Controls / System), per-game overrides — exists upstream, works as-is
- [x] **On-screen controller**: visual polish (M3 discs, pressed-state rings, editor toolbar/skins restyle); layout editor already existed
- [x] **Emulation overlay**: pause menu restyled (primary Resume, M3 cards, thermal status chip)
- [ ] Import flow: BIOS picker with validation, game import, storage permission flow (SAF) — exists upstream
- [ ] Tablet/foldable + landscape layouts

## Phase 2 — Android Hardware Support Expansion
- [x] Device capability detection layer (`hardware/DeviceCapabilities.kt`: SoC/GPU family probe, known-model table)
- [x] Renderer recommendation UI (card in Renderer settings + "Apply recommended")
- [ ] Renderer selection logic: Vulkan preferred, GLES fallback, per-GPU workarounds table — needs real-device validation
- [ ] **Mali** (Arm Immortalis/Mali-G): Vulkan path validation, driver quirk handling
- [ ] **Exynos / Xclipse (AMD RDNA mobile)**: renderer validation, workaround set
- [ ] **Google Tensor (Pixel)**: Mali-G7xx path, thermal governor awareness
- [ ] **Snapdragon/Adreno**: keep existing PCSX2 path, validate
- [ ] Performance profiles: per-device default settings database
- [x] Thermal/throttling handling: `hardware/ThermalMonitor.kt` + opt-in thermal safeguard (drops resolution when overheating, restores after)

## Phase 3 — iOS Support
- [ ] Core portability audit for iOS (JIT restrictions → interpreter/AOT strategy)
- [ ] **Metal renderer** backend for GS (or MoltenVK bridge — evaluate both)
- [ ] iOS app shell: SwiftUI library UI mirroring the Android design system
- [ ] Apple A18/A17 Pro tuning: GPU family feature sets, memory budget
- [ ] Controller support: MFi / DualSense / touch overlay
- [ ] Packaging: sideload/JIT-enable flow documentation, AltStore/SideStore support

## Phase 4 — Quality & Release
- [ ] Automated game-compat smoke test suite (screenshot diffing)
- [ ] Performance regression dashboard per SoC family
- [ ] CI: Android (Gradle + NDK) build on GitHub Actions; iOS build later
- [ ] Crash reporting + opt-in analytics
- [ ] Beta channel (Play Internal Testing / TestFlight)
- [ ] Legal hygiene: no BIOS/game distribution, GPL compliance (PCSX2 is GPLv3),
      attribution to PCSX2 and ARMSX2 projects

## Out of scope (for now)
- Windows/Linux/macOS desktop UI (core already has PCSX2 Qt UI)
- PS1/PS3 emulation
- Netplay

## Key risks
- **iOS JIT**: Apple forbids JIT outside limited entitlements → needs interpreter or
  AOT recompiler; biggest schedule risk.
- **Mali/Xclipse driver quirks**: historically the main source of graphics bugs;
  mitigated by per-GPU workaround tables and Vulkan-first strategy.
- **License**: PCSX2 is GPLv3 — our fork must stay GPL-compliant; covers/metadata
  must be user-supplied or fetched from permissive APIs.
