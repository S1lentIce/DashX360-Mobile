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

## v0.7.2 — controlled draw-split experiments
From Game settings > Performance lab, select 0, 650, 1300 or 2000 Vulkan draws per submission. This overrides only GPU.vulkan_mid_frame_submission_draws in the generated session TOML. It does not change the saved settings or global config. The first 30 valid sampled observations are excluded from the trial mean. Compare the last two reports after at least 120 valid samples per run, same baseline TOML hash, device, GPU, app version, core and non-severe known thermal state. The user must keep scene, warm cache and power mode consistent; repeat three times before choosing a value. A sampled FPS delta is not a controlled per-frame benchmark. No change automatically becomes permanent. Advisory title notes are from the pinned GAME_COMPAT.md; no automatic title patch, driver installation or recompilation. Most Wanted has no verified per-title recommendation in this pinned document.

## v0.7.4 — Smart Performance
Keeps the latest 32 system-driver trial reports per disc. Approval is tied to the report revision: users must confirm comparable scene, warm cache and visual/audio correctness after the session. Three approved trials per setting, at least 120 valid samples each, known thermal status 0–2, and a maximum 15% spread relative to median are required. A candidate must improve sampled median FPS by at least 10% relative to the current tested split. Cohorts match normalized generated configuration (draw split forced to zero), GPU, device, API, app version and backend. Earlier-version results are excluded. This does not capture native title override files, firmware/driver updates or scene identity; manual review remains necessary. Only the selected draw split is saved after confirmation; undo restores the prior explicit or inherited setting. No claims of real performance gains. No custom-driver trials are recommended. The original core is unchanged.

## v0.8.0
See CACHE-NATIVE.md and RECOMP-LAB.md. Keep shader cache conditions matched for tests. Cache identity is included in the generated configuration cohort. Native pipeline switches are experimental and default to upstream behavior.
