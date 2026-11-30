# Xendroid+ candidate lab

Baseline: DashX360 0.6.9 / XenDroid 779680ade075d2d2a4c589c6a8d57a8e26c116c0.
Candidate: https://github.com/phforner0/Xendroid-Plus/tree/37d0c53f1cc7ceb179086403027a1e7b0635248c (Nov 28, 2026). The Nov 30 frame generation merge is intentionally excluded. The project declares AGPL-3.0; review source distribution obligations and compatibility with the dashboard before distributing combined binaries. No candidate APK upload or release in this lab.

The candidate retains the Java host methods and adds native title ID, driver identity, frame histogram, shader and audio statistics. Upstream reports hardware-specific improvements to ARM64 JIT, EDRAM transfers, Vulkan pipeline/state handling and shader compilation. These are upstream results, not DashX360 benchmarks.

Validation gates:
1. Build pinned AAR; verify native payload, Java API and TOML keys.
2. Compile dashboard with candidate; no public distribution.
3. Review licensing, native initialization, graphics and input on real ARM64 hardware. Use separate test storage for shader caches and saves; back up originals.
4. Compare cold/warm runs with identical game dump, driver, 1x UMA and frame cap; at least 3 runs each, report real FPS, frame-time percentiles and thermal throttling. Do not count generated frames as emulated frames.
5. Promote only after comparable stability and performance, retaining baseline rollback.

Need for Speed: Most Wanted is a useful first benchmark but title ID, region and device are not yet confirmed. No title-specific tweaks guessed. No automatic recompilation of ISOs.
