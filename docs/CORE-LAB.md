# Next-generation core lab (v0.7.0)

Candidate: https://github.com/phforner0/Xendroid-Plus/tree/c21c84bb28d22d6e9775e313382d398d40795e5b
Baseline: rfandango/XenDroid at 779680ade075d2d2a4c589c6a8d57a8e26c116c0.

The candidate README and GAME_COMPAT.md report mobile-specific JIT, EDRAM,
shader, Vulkan command submission, audio and compatibility improvements.
Those results are upstream measurements, not DashX360 results. The candidate
is AGPL-3.0; the DashX360 upstream and this repository do not currently declare
a license in GitHub metadata. Before distributing a combined candidate APK,
review rights and AGPL corresponding-source obligations for the combined work.
Do not relicense the existing dashboard automatically.

CI compiles the candidate from pinned source, checks the actual AAR with
javap and assembles a lab APK with a separate application ID
com.zivvoz.dashx360.corelab. It publishes only a contract report and notices,
not the combined APK. The ordinary release workflow continues using baseline
XenDroid. The lab app disables normal release updates to avoid package mismatch.
No changes to stable saves or installed app data.

For local evaluation, follow candidate BUILD.md to compile :emulator-core:assembleRelease,
copy its AAR to app/libs/xendroid-core.aar, prepare the dashboard JSON using
tools/import_upstream.py and run gradle assembleDebug -PdashCoreLab=true.
Do not distribute the combined binary before license review. The separate package
requires its own imported game files; do not move or delete the original library.

Test matrix: same owned game dump, same device and GPU driver, 1x resolution,
same scene and thermal conditions. Compare cold and warm cache separately,
three 120-second runs each. Verify visuals, audio, input, pause/resume,
save persistence and crashes. Record FPS, frame intervals and thermal status
via Game settings > Last performance report > Copy diagnostic report.
Sampled FPS is the mean of native sliding-window averages; lowest sample is
not a 1% low. Old 0.6.9 reports sampled instantaneous FPS and are not strictly
comparable. Record driver separately until the host exposes a validated API.

Promotion requires real ARM64 validation and license review. Frame generation,
custom drivers, title-specific patches, and static recompilation are separate
work items and are not enabled in this lab automatically.
