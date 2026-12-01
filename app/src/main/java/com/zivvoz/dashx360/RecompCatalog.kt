package com.zivvoz.dashx360

/** Curated publisher releases; hashes pin bytes, not publisher trust or compatibility. */
object RecompCatalog {
    data class Entry(val title:String,val repo:String,val tag:String,val apk:String,val sha:String,val bytes:Long,
        val platform:String,val genre:String,val assets:String,val graphics:String,val minApi:Int,val stage:String){
        val page get()="https://github.com/$repo/releases/tag/$tag"
        val url get()="https://github.com/$repo/releases/download/$tag/$apk"
    }
    val entries=listOf(
        Entry("Need for Speed: Most Wanted","RanggaCasper/MostWanted-Android","v1.4.0","MostWanted-1.4.0.apk","6df5220be15126c64801f8b87cdaa7868c78dc53ddbb1b630fa8ca088d5def69",38784511,"Xbox","Racing","Xbox Black Edition (USA), not Xbox 360 ISO","Vulkan 1.1 / native renderer",29,"Release"),
        Entry("Sonic Unleashed","SansNope/UnleashedRecomp-Android","v0.6.1","UnleashedRecomp_0.6.1.apk","05717f167db907ca0d0f8e45112613c7e24ef0737ecdc5e192a430a047f74c34",70169911,"Xbox 360","Platformer","Own Xbox 360 dump; see game/update/DLC setup","Vulkan; other Adreno 6xx not guaranteed",29,"Release"),
        Entry("Sonic the Hedgehog (2006)","SansNope/MarathonRecomp-Android","v0.3.7","MarathonRecomp-Android-v0.3.7-arm64-v8a.apk","37d51fcb051806ff0d97a36867ab5cd36e49c1350146f10af96d91b972f2754d",46301543,"Xbox 360","Platformer","Xbox 360 dump with default.xex and xenon folder","Vulkan",29,"Release"),
        Entry("Burnout Revenge","shipa-2/Xerenge","v0.4.19","Burnout_Revenge-android-arm64.apk","ca6867a4ba14cda3f3e23c288d2e30c3332a1dd68a246d956ed9326fa8a1431d",24676316,"Xbox 360","Racing","Own Xbox 360 disc; follow author setup","Vulkan / plume",29,"Release"),
        Entry("Metal Gear Rising: Revengeance","dfdx047/Zandatsu","v1.4.1","Zandatsu-v1.4.1.apk","adecfef53f41a997f635be03c3e13f9616ea1bdfc539bf5baf7f182f1e3709d1",66637676,"Xbox 360","Action","USA / Europe Xbox 360 ISO (4B4E080A)","Vulkan 1.3; Renut or Xenia GPU",30,"Release"),
        Entry("Call of Duty: Black Ops II","SoldadoGhost/T6Requiem-APK","v2.4.1-beta","T6Requiem.apk","f701a7520d07c423bb045984adbab204f220572171661a47091a322f7dc1a84e",85317205,"PC","Shooter","Steam Zombies and Multiplayer files","Vulkan 1.0; multiplayer services external",29,"Beta"),
        Entry("Dragon Ball Z: Budokai HD Collection","dfdx047/DBZ3-Android","v0.8.0","DragonFury-0.8.0.apk","1b57215d0790a1fe08a295601102662c8d3d124821d3411d9f02a068ff97f113",150438381,"Xbox 360","Fighting","Own USA HD Collection disc","Renut / Vulkan 1.1; Xenia option",29,"Release"),
        Entry("Dragon Ball Z: Budokai Tenkaichi","dfdx047/Tenkaichi3DecompAndroid","android-v1.1.0","DragonRage-1.1.0.apk","3b495178fdff0703eab0277729a086adcbdf772f05124117662dd347f4b451c9",133936312,"PlayStation 2","Fighting","BT3 USA SLUS-21678; BT2/BT4 see author","Native decomp port; online external",29,"Release"),
        Entry("Naruto Shippuden: Storm 2","Masterllgod/naruto-storm-2-port-nativo","v0.5.43","NarutoStorm2-PortNativo-v0.5.43-arm64.apk","267d7f9956846b5f56d05a199f9bf58fb4316c93f61d655bcec5586b233ff226",27805108,"Xbox 360","Fighting","NTSC-U/J matching default.xex; no PAL","Vulkan 1.1; author recommends stronger GPU",30,"Release"),
        Entry("Mortal Kombat: Shaolin Monks","RanggaCasper/ShaolinMonks-Android","v1.1.2","ShaolinMonks-1.1.2.apk","32741e173d5bdeae2e242698a69e54976715b69f1971da7a880684b6414336af",31997288,"Xbox","Action","Own Xbox USA / Europe disc","Vulkan 1.1 / native renderer",29,"Release"),
        Entry("BLACK","RanggaCasper/Black-Android","v1.8.1","Black-1.8.1.apk","d2f721db2c0614f12889e987f1e727d77ef0a7acbba76f2cea73064efe0e8ff1",22329510,"Xbox","Shooter","Own Xbox USA / Europe disc","Vulkan 1.1 / native renderer",29,"Release"),
        Entry("Mortal Kombat: Armageddon","Masterllgod/mortal-kombat-armageddon-port-nativo","v0.2.1","MortalKombatArmageddon-PortNativo-v0.2.1-arm64.apk","4fe3ad9551f33ee13290945a24cf0f7b2bca66625aab017b1964227f54da8041",41929152,"Xbox","Fighting","Own Xbox disc; exact default.xbe per author","Vulkan; alpha, modes untested",29,"Alpha"),
        Entry("PES 2013","ismaelbarbosadossantos100-hub/pes2013-android","build-33","app-debug.apk","80bc0ece293ebd236fed1730cea1e3a46d05190fa770ebe3eba12a1500b9b555",49692637,"Xbox 360","Sports","Own game folder with default.xex","Debug preview; Mali-G57 target, not verified playable",29,"Preview")
    )
    fun filter(platform:String?=null,genre:String?=null,query:String="")=entries.filter{
        (platform==null||it.platform==platform)&&(genre==null||it.genre==genre)&&(query.isBlank()||it.title.contains(query,true)||it.repo.contains(query,true))
    }
}
