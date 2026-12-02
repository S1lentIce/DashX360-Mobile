# DashX360 Mobile

Unofficial Android adaptation of ZivvoZ/DashX360, using pinned upstream Metro XAML (7d92705cf2131e6159120cfa5ae10736ddfabf68). Original artwork, sounds and boot video are imported locally. Not affiliated with Microsoft.

## v0.4.0
Metro dashboard, original boot and loading, horizontal library, touchscreen and controller navigation, adaptive fullscreen, local profiles with gamer pictures, local achievements and contacts, source-based Guide overlay, themes, Xbox gaming hub, and signed-release update client.

Official Xbox sign-in, presence, messaging, party, global overlay, original Blades and embedded emulation/cloud streaming remain unimplemented. Cloud opens the official service externally; emulation opens installed apps. Local achievements are not official Xbox Gamerscore.

## Releases and updates
Main branch builds publish a preview if no signing key is configured. Preview APKs use ephemeral debug signing and cannot reliably be installed over previous previews. Stable releases require the same private key for every build. Configure these repository Actions secrets:

- DASHX360_KEYSTORE_BASE64
- DASHX360_STORE_PASSWORD
- DASHX360_KEY_PASSWORD
- DASHX360_KEY_ALIAS

Generate a key privately with keytool -genkeypair -keystore dashx360-release.jks -alias dashx360 -keyalg RSA -keysize 2048 -validity 10000. Keep encrypted backups and never commit the key/passwords. Base64 encode the file locally and store as the first Actions secret. Run the workflow on main after configuring secrets. First signed installation may require uninstalling the debug APK, removing local data; back up necessary data first. Future stable releases must increment versionCode and versionName and retain the same key.

The updater checks daily on startup and manually via Settings/Guide. Only stable releases with update.json are accepted. APK SHA-256, package, version and signing certificate are checked before Android confirms installation. No silent installation.

## Build
GitHub Actions builds debug and unsigned release APKs. For local builds, fetch the pinned upstream source separately and run python3 tools/import_upstream.py /path/to/upstream app/src/main/assets/upstream/metro.json, then gradle assembleDebug.

The initial unrelated Blades prototype is removed from active source; Git history is preserved.

## v0.4.1 startup hotfix
Optional boot media/audio/update checks are deferred; malformed preference lists are handled; a failed startup has a diagnostic screen and safe-mode retry without clearing user data. CI now requires an Android emulator launch smoke test before publishing. Root cause on the reported phone remains unconfirmed until logs or a device retest are available.

## v0.5.0 — integrated gaming experience

CloudActivity hosts the official Xbox website in an internal WebView with HTTPS navigation restricted to known Microsoft/Xbox domains, browser fallback, fullscreen video support and a dashboard return. WebView is experimental and not an officially supported Xbox browser; no Microsoft login or playable stream is guaranteed. No account passwords are intercepted or stored by launcher code.

The Xbox 360 virtual disc library imports user-owned ISO/XEX/ZAR files into app-specific storage and retains a persistent collection. No game downloads or bundled games. NativeDiscActivity is an experimental same-APK host using the XenDroid ARM64 core JNI API, isolated in :emu. The regular release does not bundle the core. The separate embedded_core.yml workflow fetches pinned source 779680ade075d2d2a4c589c6a8d57a8e26c116c0, builds its AAR with upstream toolchain and packages it into a test APK. Native boot, GPU compatibility, controls and game execution remain unverified; do not treat this artifact as a stable release. Upstream: https://github.com/rfandango/XenDroid (Xenia Edge; preserve upstream license notices and source). Minimum for experimental native build: Android 10, ARM64, Vulkan; device performance varies. No changes to permanent signing setup.

## v0.5.1
Update discovery scans stable and preview releases with SHA-256 and signer metadata. Compatible signing certificates are preferred; incompatible ones show a migration notice. Existing previews cannot discover these new releases until upgraded manually once. Permanent signing requires tools/setup-signing.ps1 run locally by the owner, then a workflow run on main. Never regenerate or expose the key; back up data before uninstalling. The virtual tray now persists inserted discs and supports play/eject. Native CI explicitly installs Android command-line tools.

## v0.5.2 — Virtual library and local achievements
Persistent launcher-only achievements with dated unlocks and cumulative gamerscore, migration from previous local app/pin milestones, disc cover import, disc options via controller X or long press, storage checks and determinate import progress. Xbox Live and game-native achievements remain unimplemented. Native CI overrides obsolete SDK tools package. Native ARM64 compatibility is still experimental. Permanent APK signing remains owner-configured.

## v0.6.0 — Player center and artwork
Automatic Xbox 360 box art uses the public xenia-manager/x360db catalog, local cache, unique title or explicit ID matching, user-confirmed search for ambiguous titles, and manual cover overrides. No ROM downloads. The library adds title search, favorites and import ordering. The profile and achievement screens use a Metro-style player center; unlocks display a local animated banner. Native experimental sessions add touch digital buttons, FPS toggle and Guide options. Native playback, analog touch sticks, official Xbox Live services, cloud streaming compatibility, original 3D avatars, per-title graphics and complete Blades parity remain unverified or unimplemented. The stable preview still does not bundle the native core; permanent signing remains owner-configured.

## v0.6.1
Adds bounded XEX2 Title ID parsing, matched catalog publisher/developer/release data, touch analog sticks and per-disc touch/FPS preferences. ISO/ZAR Title IDs still rely on title or filename; no native runtime or official Xbox account verification claimed. Configurable graphics, cloud streaming playback, and complete original interface parity remain pending.

## v0.6.2 — In-app System Update
The Metro-inspired update panel checks GitHub releases, displays the available version and notes, downloads privately with byte/percentage progress, supports cancellation and retry, verifies SHA-256/package/version/signing certificate, reuses a verified cached APK, and launches Android's installer directly. No browser or GitHub page is opened. Android may require a one-time unknown-source permission and confirmation; replacing the app restarts its process. Mismatched signing certificates cannot be migrated in place; the owner must configure the permanent release key via tools/setup-signing.ps1. No automatic uninstall or signature bypass.

## v0.6.3 — Metro menus and updater build fix
Fixes the Kotlin literal syntax failure in v0.6.2's progress text. Console settings, display, themes, original resources and the dashboard library filter now use a custom full-screen Metro scene with green selection, side descriptions, a scrollable seven-row window, controller/analog/touch navigation and a back stack. Android permission, file picker and other platform-required screens remain native. Other legacy dialogs (e.g. text entry, local contacts, pin management and native session guide) have not all been migrated. Permanent signing and device verification remain required.

Additional Metro menu migration: pin management, search results, local contacts, and offline Xbox service screens. Text entry uses a custom styled panel with the Android keyboard; system permission and document picker remain native. Pin changes persist immediately.

## v0.6.4
Includes the extended custom Metro menus for contacts, pins, search and offline services. Separate version code ensures release assets are not confused with the initial 0.6.3 settings hotfix.

## v0.6.5 — Source-based profile and achievements
Boot playback uses center-crop to fill the physical display without stretching or dashboard bleed; the loading overlay fills the physical display even with original 16:9 framing. Settings use a dedicated scrollbar in the gutter with independent selection bounds. Profile and achievements now render in MetroScene using original upstream MainWindow.xaml ProfileEditorOverlay and GuideWindow.xaml AchievementsOverlay geometry, palette, gamer card, game list, and achievement icon grid. Local-only scores and unavailable Xbox services are clearly distinguished. Native document picker and text input remain necessary. The old PlayerCenterActivity is no longer reachable from the app.

## v0.6.6 — Integrated ARM64 distribution and startup updates
Main releases require the native-core workflow, dashboard smoke test, ARM64 APK build and verification of libe.so and core configuration. The primary APK includes the experimental XenDroid core; no gameplay guarantee. Minimum Android 10/ARM64/Vulkan; upstream recommends Snapdragon Gen 2+ / Adreno 740+. Upstream source revision and license are retained. Dashboard-only test artifacts remain separate, not published as the primary release. Update checks run on each dashboard entry after boot without persisted notification suppression; network and signature compatibility still apply. Cover matching supports alternative IDs and identical-art duplicates, plus a catalog mirror fallback. Ambiguous titles still require user selection. Permanent signing remains owner-configured.

## v0.6.7 — Emulator Metro redesign
The disc library now renders a source-inspired horizontal cover strip, vector action icons, separate details panel, green selection, controller/keyboard/touch input, animated scrolling and asynchronous bounded cover cache. The in-game Guide uses a custom canvas overlay with resume, touch controls, opacity, FPS and exit. Touch D-pad and Guide icons use drawn paths instead of glyphs; A/B/X/Y remain controller labels. Existing virtual discs and preferences are retained. Some text entry/import/confirmation dialogs remain native; native gameplay and the new layout still require device validation.

## v0.6.8 — graphics options and release repair
Corrects the mixed Int/Double star icon radius that prevented Kotlin compilation in 0.6.7. Main releases now gate native compilation on a successful dashboard build and smoke test and avoid the redundant experimental APK build on push. The disc options expose per-game graphics presets, render scale, frame cap, guest display mode, async shader skip, refresh cap and shader cache. Settings are written to a separate launch TOML from the existing global config, with whitelisted upstream schema keys and no global config replacement. 2x/3x may exceed device capabilities and change readback compatibility; presets are suggestions, not measured performance. Custom Vulkan driver loading remains unimplemented. Native execution and per-game settings require ARM64 hardware testing. Preview signing is unchanged.

## v0.6.9 — performance diagnostics
Adds per-disc shader pipeline thread, audio queue and Vulkan draw-split controls; guards scaled rendering against the pinned core's UMA restriction; caches JNI method lookup and suppresses redundant input events; samples real native FPS and frame time once per second, saves local session reports, and warns on severe Android thermal status. No measured FPS improvement is claimed. See docs/PERFORMANCE.md for reproducible testing and recomp research.

## v0.7.0 — Next-generation core laboratory
Keeps pinned baseline XenDroid for releases. Adds isolated Xendroid+ build/contract validation and a separate lab application ID; CI does not distribute the combined lab APK pending license review. Performance reports now use sampled native sliding-window FPS, retain the previous report, record device/GPU/core/config identity and support copying diagnostics. No speed increase or candidate runtime compatibility is claimed. See docs/CORE-LAB.md.

## v0.7.1 — Universal hardware policy
Auto profile for untouched games, conservative Adreno thread budgets and stock fallback on other/unclassified GPUs. Hardware diagnostics read actual Vulkan GPU identity after native launch, SoC, RAM and available CPU count. Reports include profile/hardware and cautious recommendations. Adds policy unit tests to release gate. No measured speedup, universal device support, new core or custom drivers claimed. See docs/HARDWARE-PROFILES.md.

## v0.7.2
Adds an opt-in performance lab with temporary Vulkan draw-split trials, warm-up exclusion, matched session comparison and pinned upstream title guidance. The stable core remains unchanged. See docs/PERFORMANCE.md. Real FPS gains require device testing.

## v0.7.3 — Experimental Vulkan driver manager
Imports explicitly selected single-library AdrenoTools ZIPs into private storage with bounds, metadata, ELF and SHA-256 checks. One-shot launch through the pinned native libadrenotools path, system driver on normal Play, no forced clocks. Reports identify requested driver. Native hooks must be present in the release. See docs/VULKAN-DRIVERS.md. No real-device compatibility or FPS gains claimed.

## v0.7.4 — Smart Performance
Adds a bounded local trial history, manual validation, repeatability checks, measured draw-split recommendations and reversible per-disc application. Touch scrolling is available in the shared Metro overlay. Device testing and actual speed gains remain pending.

## v0.8.0 — Cache manager, native tuning and recomp lab
Includes opt-in isolated system cache with reversible reset, custom-driver cache isolation, native pipeline controls and reduced redundant JNI polling. Adds a synthetic PPC-to-C++ translator, host execution tests and Android ARM64 cross-compilation check. No game recompilation runtime or measured FPS improvement yet. See docs/CACHE-NATIVE.md and docs/RECOMP-LAB.md.

## v0.8.1
Canonicalize the Android app-data parent before verifying managed cache paths so legitimate Android storage aliases do not invalidate the symlink guard. Explicit confirmation callback label. Supersedes 0.8.0 for cache handling.

## v0.8.2 — Native runtime lab
Extends the synthetic AOT translator with bounded branches/loops, CR0 comparison, aligned big-endian word memory and execution limits. Host tests execute generated C++; ARM64 JNI fixture is packaged in normal integrated APKs and can be explicitly run from Native Recomp Lab. No game runtime is available. Adds opt-in quiet native logging; keep default logs for troubleshooting. Stable XenDroid JIT is unchanged.

## v0.9.0 — Hybrid execution preview
Read-only XEX2 metadata analyzer, original Grid Runner PPC AOT demo with bounded graphics service, ARM64 JNI entrypoint and explicit JIT/AOT-demo/cloud routes in Metro Execution Center. Host and Android build tests configured. No commercial game recompilation, real Xbox kernel/Xenos translation or measured FPS gain. See docs/RECOMP-LAB.md.

## v0.9.1 — Marketplace, audio and social foundation
Shared back audio uses imported original resources with a local tone fallback. Cloud WebView allows media playback and requests media audio focus; browser fallback remains necessary if WebRTC audio is unsupported. Recomp Marketplace lists three pinned Android publisher APKs, downloads only the APK, checks exact byte count and SHA-256, and hands installation to Android after explicit confirmation. Original owned game data must be supplied to each port. No silent install, no commercial game files. Local avatar editor uses original 2D artwork and persistent customization. Xbox Live menu links to official services; no Xbox account token, friends/presence, achievements sync or official avatars are implemented. Full Xbox services depend on authorized access. Device validation pending.

## v0.9.2 — Expanded Recomp Marketplace
13 curated pinned third-party APKs, original platform/genre filters, installed-through-marketplace view, release maturity, exact game-data guidance and graphics requirements. Most Wanted Xbox Black Edition featured. Download cache namespaced by publisher and release; corrected hardware Back navigation. SHA-256 only verifies bytes. All device compatibility, ports and installation flows require testing. See docs/RECOMP-CATALOG.md.

## v0.9.3 — Metro Marketplace and manual game library
Full-screen Canvas marketplace with featured tiles, cover grid, search, filters, touch/controller navigation, detailed per-port requirements, explicit install and opt-in My Games membership. Xbox 360 covers use existing x360db exact-match lookup; missing/unavailable art uses vector fallback. Public release does not mean stable. The rejected 2D editor is replaced by the 360sona official online editor in a restricted WebView with external browser fallback. This is not the native SDK and does not synchronize avatar manifests or Xbox Live data. Native 360sona SDK requires the owner's registered app and license. See docs/INTEGRATIONS.md. Device tests pending.

## v0.9.4 — Touch, onboarding and Xbox authorization
First-run tutorial (Portuguese/English), accurate footer hitboxes, drag navigation, single-tap library launch, mapped original tile actions and clear unsupported-service routes. Marketplace shows download progress. Avatar Studio defaults to supported browser; experimental WebView has visible navigation and connection help. Native 360sona SDK remains unlicensed/unavailable. Xbox account screen supports explicit Microsoft device authorization with the owner's registered public client ID and Xbox User Token exchange; no credentials captured, no persisted tokens or XSTS/profile sync. No authorization validated against live services. See docs/ACCOUNT-AVATAR.md.

## v0.9.6 — Console setup and library experience
Resource opt-in prompt precedes the new eight-step interactive first-run tutorial. Existing assets are detected; no automatic download. Import shows resource count and supports cancellation, failure retry or skip. Tutorial demonstrations never alter real library contents. My Games supports sort by title, recent and pins, game actions, cover reset and app settings. Adds hardware diagnostics and a cached APK download center with SHA-256 revalidation, explicit deletion and installer return refresh. Still experimental; account/3D SDK limitations unchanged.

## v0.9.7 — Native avatar gallery and update reliability
Native Filament 1.56 GLB gallery imports a user-authorized, self-contained model, supports orbit/zoom and first embedded animation, and persists a private local copy. No original Xbox avatar assets, renderer SDK licence or native wardrobe editing included. Account authorization remains limited to the registered app's temporary Xbox User Token. Updater persists verified-download metadata across process recreation, rechecks before retry, restores installer permission flow, exposes automatic checks and signer diagnostic. Signed release publishing refuses unexpected certificate changes after the first stable release. Current previews use temporary signing; the owner must configure permanent signing using tools/setup-signing.ps1. No signature bypass or silent installation. Existing mismatched installations need a separately planned data migration. Device tests pending.

## v0.9.8 — Licensed Classic Avatar Studio (optional local build)
Adds an optional C++/JNI GLES renderer integration for the owner's 360sona Android SDK, stock wardrobe and random outfit controls, local appearance saving, rotation and zoom. The app-specific SDK is deliberately excluded from Git and CI releases; see docs/SONA-SDK.md. Real device and licensed build tests pending. Default builds retain the existing gallery and browser routes.

## v0.9.9 — Brand icon and build resilience
Uses the owner-supplied central DashX360 emblem (no wordmark), cropped to 192x192 WebP, as the launcher and round icon, with Android adaptive masking. Adds Gradle dependency caching to native CI and bounded retries for transient HTTP 429/502/503/504 and network errors. Ordinary compilation errors still fail. The licensed 360sona SDK remains excluded from standard releases; no emulator or save changes.

## v0.9.10 — 1.0 release candidate
Fixes the optional GLB gallery's empty/error state, adds explicit format validation and preserves prior model files on invalid import. Licensed Studio uses Android HTTPS for the SDK's native check and asset gate, expands stock face and colour controls, and opens directly on a licensed build. Adds a manual owner-authorized SDK build workflow; ordinary releases still do not contain the private SDK. Not a stable 1.0 release: real device tests, authorized Xbox services, full avatar/account synchronization and signing migration remain open.

Read-only 360sona sign-in now uses the registered deep link and PKCE, lists saved avatar slots, and imports a selected local manifest with consent. Full Xbox Live and online write access are not included. See docs/SONA-SDK.md.

## v0.9.12 — Backup and migration RC
Local opt-in verified backup/restore via Android document picker, optional disc copies, scoped save/content and profile settings export, conflict checks and path/digest validation. Update signature mismatch now links to backup. Signed builds remain prereleases until validation. No separate app private saves or credentials included. See docs/BACKUP-MIGRATION.md. Device validation pending.
