# DashX360 Mobile — upstream port work in progress

This branch replaces the default launcher entry point with an Android scene adapter
for the **original DashX360 Metro XAML**, not a hand-designed Blades clone.

Original project: https://github.com/ZivvoZ/dashx360
Original creator: ZivvoZ / DashX360. Xbox 360 dashboard interface: Microsoft / Xbox.
This is unofficial, not affiliated with Microsoft, and provides no official Xbox LIVE access.

## Provenance

The importer reads the eight original views, the original header positions in
MainWindow.xaml, and the MetroTheme.xaml background gradient from upstream
revision 7d92705cf2131e6159120cfa5ae10736ddfabf68. It extracts tile geometry,
labels, commands and artwork references; Android renders this data at the
original 1280x720 logical resolution. The renderer is a compatibility subset,
not WPF or a complete source-code port. It does not claim pixel parity.

The upstream graphics and sounds may include third-party copyrighted material.
They are not bundled by the new importer. To preview the original artwork,
import your own legitimately obtained upstream source ZIP in the app.
Existing prototype resources are retained in the old activity for comparison.

## Build and use

GitHub Actions fetches the exact upstream commit and generates the scene before
building the debug APK. Download the DashX360-upstream-port-debug artifact from
a successful run. For local builds, checkout the pinned upstream source separately:

    python3 tools/import_upstream.py /path/to/dashx360 app/src/main/assets/upstream/metro.json
    gradle assembleDebug

The default activity now opens Metro. Touch the header or use LB/RB to change tabs.
D-pad and A navigate/select, B returns home, Y opens a temporary native menu.
Choose Import ZIP on first launch to import graphics into private app storage.

## Implemented in this stage

- Source-driven Metro tab geometry, header, tile labels and commands.
- Original artwork references and local ZIP importer with size/path validation.
- Native app/game launching, recent apps, local pins, local profile and search.
- Android controller and touchscreen navigation.
- Old Blades prototype remains available from the temporary menu.

## Not yet ported

- WPF MainWindow and control templates, animations, gradients and binding system
  beyond the supported subset, vector paths and complete typography.
- Original Blades renderer, Guide windows, boot video, audio and themes.
- C# domain models/services, Steam integrations, friends/party and achievements.
- Original overlays, background layers and all dashboard command implementations.
  Unsupported actions display a clear message rather than fake online data.
- Global guide overlay over other Android apps.

This is a source-backed first stage, **not a completed authentic port**.
Visual comparison on a real Android device and successful CI are required.

## Stage 2 — Android visual parity work

The app can now download the pinned source archive directly from upstream on explicit user request, or import a local ZIP. Boot video, original sound files and graphics are stored privately on the device. Nothing is redistributed in this update. Startup uses the original video followed by a native adaptation of the XAML loading ring. The Metro library uses the original 188×327 cover-card geometry with scrolling, local installed apps, filters and user-selected cover images. Focus scaling follows the original 1.07/160ms template. Library entrance and tab movement are native approximations. No online achievement or Xbox LIVE integration is claimed. Build and on-device parity remain to be checked.

## Stage 3 — Adaptive display, responsive navigation and gaming hub

The full-screen mode fills the wide display with the original gradient without stretching the 16:9 tiles. Original framing is optional. Tab navigation animates outgoing and incoming pages; joystick/D-pad, Bluetooth/USB Android gamepads, shoulder buttons, touch gestures and stick repeat are supported by the launcher. Image decoding runs off the UI thread, missing images are memoized, and original UI sounds use preloaded SoundPool. The library animates focus scrolling. Xbox Gaming is available in Games or via X, opening the official cloud service in a supported external browser, Remote Play, or installed Xbox 360 emulators. This is an integration hub, not a bundled emulation core or an embedded cloud client. Local achievements are distinct from Xbox Live achievements; no official sign-in/friends integration is claimed. A complete native emulator needs a separately audited ARM64 core, NDK/JNI, Vulkan and licensing work. Device tests and visual parity remain outstanding.
