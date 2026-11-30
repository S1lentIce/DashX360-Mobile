# Performance strategy (2026-11-30)

The release continues to use pinned XenDroid ARM64 JIT / Vulkan, not a new unvalidated emulator fork.
Sources:
- https://github.com/rfandango/XenDroid/blob/779680ade075d2d2a4c589c6a8d57a8e26c116c0/emulator-core/src/main/assets/config/default_config.toml
- https://github.com/rfandango/XenDroid/blob/779680ade075d2d2a4c589c6a8d57a8e26c116c0/GAME_COMPAT.md
- https://github.com/phforner0/Xendroid-Plus
- https://github.com/GerryLarios/xenonrecomp
- https://github.com/nimauria/xenon-recomp

## Safe baseline
1x, UMA readback inherited, persistent shaders, stock core options, 30 FPS cap for performance profile. Never globally apply title-specific workarounds. Higher render scales need a compatible readback configuration. Audio buffering trades latency for stability. More pipeline threads or more Vulkan submissions may help or hurt depending on GPU and CPU.

## Measurement
Use the same phone, game dump, scene, ambient conditions, settings, and power mode. Measure a cold shader-cache run and a warm run separately. Change a single variable per test. Repeat each test three times for at least 120 seconds after warm-up. Compare average FPS, frame-time distributions (requires future per-frame instrumentation), memory, thermal throttling and visual correctness. In-app reports sample once per second, are not 1% lows, and are not benchmarks by themselves. Do not clear save data or shader cache routinely.

## Upstream candidate
Evaluate Xendroid+ on an isolated branch with pinned commit, AAR/JNI contract checks, upstream licenses and device tests. Investigate ARM64 JIT, Vulkan command submission, shader cache and EDRAM memory improvements; do not blindly replace the working core. Compare against baseline before promotion.

## Recomp research
Static PPC-to-native recompilation is a title-specific project, not an automatic generic ISO optimization. It requires a legal user dump, executable analysis, native graphics/kernel/audio runtime, game-specific work, and ARM64 build and tests. The general emulator remains fallback. A future optional adapter could integrate individually validated native game ports; no executable downloads or game assets are bundled. No recomp backend or speed gains claimed here.
