package com.zivvoz.dashx360

/** Requirements from publisher documentation. Unknowns remain explicit. */
object RecompRequirements {
    data class Guide(val files:String,val setup:String,val storage:String,val optional:String,val ram:String="Not stated in catalog")
    fun forEntry(e:RecompCatalog.Entry):Guide=when(e.repo){
        "RanggaCasper/MostWanted-Android"->Guide("Xbox Black Edition USA ISO, or default.xbe + NFS folder. SHA-1: f636a16af04171089f879a4bed646e185c734233","Install APK, open port, grant its requested storage access, copy your files into MostWanted at root of shared storage or SD.","4 GB game and saves (author)","Optional car mods; no separate runtime download documented.","4 GB")
        "RanggaCasper/ShaolinMonks-Android"->Guide("Xbox USA/Europe ISO, or default.xbe + GAMEDATA.WA* and original folders. SHA-1: 20e283c44fdb6062a760e4732d765036bac18067","Open installed port, grant its storage access, place files in ShaolinMonks at storage root.","4 GB game and saves (author)","No separate public runtime documented.","4 GB")
        "RanggaCasper/Black-Android"->Guide("Own Xbox USA/Europe ISO or default.xbe and accompanying data folders.","Open port and grant requested access; place files in Black at storage root.","2 GB game and saves (author)","Optional controller / gyro; no separate runtime documented.","4 GB")
        "SansNope/UnleashedRecomp-Android"->Guide("Own Xbox 360 dump. Check required title update and optional DLC in developer guide.","In port: Game files > Install game / DLC; select extracted folder, ZIP or ISO/update packages.","Depends on dump, updates and DLC.","Optional DLC, mods and compatible GPU driver. Follow author guide.")
        "SansNope/MarathonRecomp-Android"->Guide("Own Xbox 360 dump containing default.xex and xenon folder.","In port: Game files > Install game / DLC; select extracted folder or ZIP.","Depends on original dump.","Optional DLC and compatible driver; consult author.")
        "shipa-2/Xerenge"->Guide("Own Xbox 360 Burnout Revenge disc, including matching default.xex.","Follow Android setup in publisher release; title data must come from your disc.","Not confirmed; allow space for extracted files.","Optional controller; consult setup guide.")
        "dfdx047/Zandatsu"->Guide("Own Xbox 360 ISO (USA/Europe), Title ID 4B4E080A.","Open port > Game files > Import ISO; keep ISO at its chosen location.","About 8 GB free for ISO (author).","Owned DLC optional; Turnip/PanVK optional when supported.")
        "SoldadoGhost/T6Requiem-APK"->Guide("Original Steam Black Ops II including Zombies and Multiplayer files.","Install APK; follow port launcher to configure required game files.","Not confirmed; depends on Steam files and mods.","Optional supported Vulkan drivers; network services external.","6 GB listed by author")
        "dfdx047/DBZ3-Android"->Guide("Own USA Xbox 360 Budokai HD Collection disc / extracted folder.","Import disc using Dragon Fury launcher; consult developer guide.","Depends on imported disc(s).","Optional owned PS2 discs for Gateway modes; optional GPU driver.")
        "dfdx047/Tenkaichi3DecompAndroid"->Guide("BT3 USA SLUS-21678 ISO. BT2 and BT4 require their matching images; see publisher.","Import each legally owned compatible image in Dragon Rage.","Depends on imported games.","Optional supported online service; BT4 is a separate mod.")
        "Masterllgod/naruto-storm-2-port-nativo"->Guide("Xbox 360 NTSC-U/J, no PAL. default.xex SHA-1 7e7d863f6e35b4294f392f7f3331056dc8e99002.","Open port and choose original folder containing default.xex.","Depends on extracted original files.","Optional FSR/frame interpolation; generated FPS is not gameplay FPS.")
        "Masterllgod/mortal-kombat-armageddon-port-nativo"->Guide("Xbox USA original default.xbe SHA-1 24074b8f58a0c10f2dee6862be3ebd267ac1e164 plus disc folders.","Copy owned files into a folder and select it from port.","About 4.6 GB game files (author).","Alpha: several modes and saves not validated.","4 GB min; 6 GB recommended")
        else->Guide(e.assets,"Follow the pinned release's installation instructions.","Not verified; depends on source files.","No separate dependencies verified; check upstream.")
    }
    fun stage(e:RecompCatalog.Entry)=if(e.stage=="Release")"Public release • maturity not declared" else e.stage
}
