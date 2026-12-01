# Vulkan driver manager (experimental)

Pinned upstream source: https://github.com/rfandango/XenDroid/blob/779680ade075d2d2a4c589c6a8d57a8e26c116c0/emulator-core/src/main/cpp/xenia/src/xenia/ui/vulkan/vulkan_instance.cc
Package format: https://github.com/bylaws/libadrenotools/blob/master/tools/ADPKG.md

From the disc library choose X > Game settings > Vulkan driver manager. Import a trusted, flat AdrenoTools ZIP with meta.json and exactly one ARM64 .so named by libraryName. Upstream recommends https://github.com/whitebelyash/AdrenoToolsDrivers/releases and https://github.com/StevenMXZ/Adreno-Tools-Drivers/releases; choose only a release explicitly compatible with your GPU and Android. No packages are bundled or downloaded automatically. These are native code and can access app data; format/ELF/hash checks do not prove safety or authenticity.

Normal Play always uses the system loader. A selected custom driver applies only to that launch via Vulkan.vulkan_lib_path and the existing libadrenotools loader; the next ordinary launch returns to stock even after a crash. No root, no device-wide driver change, no forced clocks. The report records the requested driver (not proof that it initialized). The system GPU probe remains the hardware identity. APK build checks both loader hooks; actual driver initialization, visual correctness and speed need ARM64 device tests. Four imported packages maximum; removing one does not touch games or saves. Unsupported multi-library packages are rejected.

Compare the same game, same settings and scene, warmed shaders and similar thermal status. Do not assume Turnip is faster. A custom driver uses the existing core shader-cache mechanism; driver-specific cache behavior has not yet been validated. Do not use the new driver for important save sessions before testing.
