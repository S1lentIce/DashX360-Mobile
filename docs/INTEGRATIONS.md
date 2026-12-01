# Integration research and limits

## Applied
- xenia-manager/x360db: existing cover catalog, now used for Xbox 360 Marketplace tiles. Strict exact-match or known Title ID, no invented matches; artwork remains third-party. Original Xbox / PS2 and PC artwork needs a verified source; fallback is vector.
- 360sona.com: opens the provider's official 3D editor; restricted WebView, external browser fallback. No native SDK or Microsoft account synchronization. Retain attribution. Native SDK: owner registers app, accepts developer terms and SDK licence, downloads Android package stamped for the app; optional native editor availability must be confirmed. See https://360sona.com/devs/docs/install and https://360sona.com/devs/docs/guides/editor. Do not commit private keys, use another app's licence or bundle unlicensed avatar assets.

## Evaluate, not integrated
- https://github.com/mfrafael/xenia-dashboard — controller-first dashboard layout and library UX; desktop architecture, inspect licence before reusing code.
- https://github.com/CrownParkComputing/Xbox360-Native-Ports — Android ReXGlue adaptations and platform/runtime changes; inspect licence, pin and compare before code reuse.
- https://github.com/fabegalo/x360-native — experimental original dashboard and runtime recompilation; currently desktop-oriented, not a drop-in Android core.
- https://github.com/hedge-dev/XenonRecomp — static PPC translation research, title-specific runtime needed.
- https://github.com/bylaws/libadrenotools — already used by pinned XenDroid; no need to add a redundant dependency.

## Marketplace
Each APK is pinned to a publisher release with size and SHA-256 checks; all original game content stays user supplied. No separately downloadable runtime dependencies were confirmed for these selected APKs. Driver/mod/DLC options are not mandatory downloads unless the publisher documents them. The app cannot inspect another app's private game data or claim its setup is complete. The install flow ends with Android's confirmation and the publisher's own setup. No automatic app additions: My Games starts empty except its management tile, preserving existing pins, recent history, disc imports and APK installations. Explicit selection only. Marketplace downloads are single-session, not a background queue.

Device verification required for WebGL editor, controller navigation, cover fetching, install flow and gameplay. No license accepted or account created on behalf of the owner.

Publisher release-tag artwork verified for RanggaCasper's three Xbox ports (app icons) and Dragon Rage (banner). Images are fetched with size/dimension bounds; remaining missing artwork uses vector fallback. Not every tile has a game cover.
