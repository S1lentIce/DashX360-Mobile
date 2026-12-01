# Recomp Marketplace catalog — 2026-12-01

Catalog research uses the supplied K1RA video summary as discovery leads, plus Recompa (https://recompa.app/) and direct developer repositories. All 13 entries are pinned APK assets identified by GitHub release metadata. Hashes establish byte identity, not malware safety, legal clearance or actual device compatibility. The launcher downloads only the publisher APK after confirmation, not game files. The platform column is the required original version, not Android host. Minimum API is our conservative launcher policy, not necessarily the upstream minimum.

| Title | Original platform | Pinned release | Status | Developer source |
|---|---|---|---|---|
| Need for Speed: Most Wanted | Xbox | v1.4.0 | Release | https://github.com/RanggaCasper/MostWanted-Android/releases/tag/v1.4.0 |
| Sonic Unleashed | Xbox 360 | v0.6.1 | Release | https://github.com/SansNope/UnleashedRecomp-Android/releases/tag/v0.6.1 |
| Sonic the Hedgehog (2006) | Xbox 360 | v0.3.7 | Release | https://github.com/SansNope/MarathonRecomp-Android/releases/tag/v0.3.7 |
| Burnout Revenge | Xbox 360 | v0.4.19 | Release | https://github.com/shipa-2/Xerenge/releases/tag/v0.4.19 |
| Metal Gear Rising: Revengeance | Xbox 360 | v1.4.1 | Release | https://github.com/dfdx047/Zandatsu/releases/tag/v1.4.1 |
| Call of Duty: Black Ops II | PC | v2.4.1-beta | Beta | https://github.com/SoldadoGhost/T6Requiem-APK/releases/tag/v2.4.1-beta |
| Dragon Ball Z: Budokai HD Collection | Xbox 360 | v0.8.0 | Release | https://github.com/dfdx047/DBZ3-Android/releases/tag/v0.8.0 |
| Dragon Ball Z: Budokai Tenkaichi | PlayStation 2 | android-v1.1.0 | Release | https://github.com/dfdx047/Tenkaichi3DecompAndroid/releases/tag/android-v1.1.0 |
| Naruto Shippuden: Storm 2 | Xbox 360 | v0.5.43 | Release | https://github.com/Masterllgod/naruto-storm-2-port-nativo/releases/tag/v0.5.43 |
| Mortal Kombat: Shaolin Monks | Xbox | v1.1.2 | Release | https://github.com/RanggaCasper/ShaolinMonks-Android/releases/tag/v1.1.2 |
| BLACK | Xbox | v1.8.1 | Release | https://github.com/RanggaCasper/Black-Android/releases/tag/v1.8.1 |
| Mortal Kombat: Armageddon | Xbox | v0.2.1 | Alpha | https://github.com/Masterllgod/mortal-kombat-armageddon-port-nativo/releases/tag/v0.2.1 |
| PES 2013 | Xbox 360 | build-33 | Preview | https://github.com/ismaelbarbosadossantos100-hub/pes2013-android/releases/tag/build-33 |

Most Wanted is the Xbox original Black Edition USA port, not the Xbox 360 dump. Storm 2 in the selected public Shadow repository is an Xbox 360 recomp, not the Windows port mentioned in the video; PES 2013 is an unrelated Xbox 360 debug preview, not a verified Bruno Souza/Shadow PC port. T6 Requiem requires Steam files and the README describes Vulkan with DXVK ARM, not a confirmed fully native renderer for every version. Dragon Rage is a PS2 decomp port, not a 360 recomp. God of War Collection (De Santa), MK9 (Shadow), Underground 2, Inside and GTA V: no qualifying direct release verified in this pass; do not present them as downloadable. Review separately before adding. Never scrape APK download URLs from mirrors or crowd-sourced listings automatically.

Future performance studies: compare native renderers (Renut, plume, XboxXBE-Recomp Vulkan) vs GPU emulation on the same game and device where supported. Observe shader prewarming, render-target lifetime, texture compression, internal resolution, thermal state and actual frame intervals. Frame interpolation is output FPS, not native gameplay FPS. Optimizations are title/renderer-specific and not directly transplantable to XenDroid. No benchmark on DashX360 device performed.
