package com.zivvoz.dashx360
import android.app.Activity
import android.os.Bundle
import android.view.*
import android.widget.FrameLayout
import java.util.Locale

class TutorialActivity:Activity(){
    private lateinit var root:FrameLayout
    private var index=0
    private val pt=Locale.getDefault().language=="pt"
    private fun t(a:String,b:String)=if(pt)a else b
    private val pages get()=listOf(
        t("Bem-vindo ao DashX360","Welcome to DashX360") to t("Um dashboard inspirado no Xbox 360. Deslize para os lados para mudar de aba; toque em um bloco para abrir.","An Xbox 360-inspired dashboard. Swipe sideways to change tabs; tap a tile to open it."),
        t("Controles e toque","Controls and touch") to t("A confirma, B volta, X abre ações e Y abre opções. No controle, use D-pad e LB/RB. Os botões na tela também podem ser tocados.","A selects, B goes back, X opens actions, Y opens options. Use D-pad and LB/RB on a controller. On-screen buttons are touchable."),
        t("Meus jogos","My Games") to t("Abra Manage My Games e escolha os aplicativos Android que devem aparecer. Remover da biblioteca não desinstala nada.","Open Manage My Games and choose the Android apps you want to display. Removing from the library does not uninstall them."),
        t("Jogos Xbox e recompilações","Xbox games and recompilations") to t("Importe seus próprios discos ISO/XEX/ZAR no drive virtual. O Marketplace instala ports separadamente; confira os arquivos originais exigidos.","Import your owned ISO/XEX/ZAR discs into the virtual drive. Marketplace installs ports separately; check the required original files."),
        t("Conta e avatares","Account and avatars") to t("Xbox Live exige um aplicativo Microsoft autorizado. Avatar Studio usa o editor web 360sona enquanto o SDK nativo não está registrado.","Xbox Live needs an authorized Microsoft app. Avatar Studio uses 360sona's web editor until the native SDK is registered."),
        t("Pronto para jogar","Ready to play") to t("Use Configurações para áudio, tema, atualizações e recursos originais. Este tutorial pode ser aberto novamente.","Use Settings for audio, theme, updates and original resources. You can replay this tutorial.")
    )
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;index=state?.getInt("step",0)?.coerceIn(0,pages.lastIndex)?:0;root=FrameLayout(this);setContentView(root);showStep()}
    override fun onSaveInstanceState(out:Bundle){out.putInt("step",index);super.onSaveInstanceState(out)}
    private fun done(){getSharedPreferences("upstream",0).edit().putBoolean("tutorial_seen_v1",true).apply();finish()}
    private fun showStep(){
        root.removeAllViews();val (title,description)=pages[index]
        val rows=listOf(MarketView.Card(description,"info",enabled=false),MarketView.Card(if(index==pages.lastIndex)t("Concluir","Finish")else t("Continuar","Continue"),"right"),
            MarketView.Card(if(index==0)t("Pular tutorial","Skip tutorial")else t("Anterior","Previous"),"back"),MarketView.Card(t("Sair do tutorial","Exit tutorial"),"exit"))
        // Use a full-screen page with wrapped instructional text.
        val v=MarketView(this,title,t("Primeiros passos","Getting started")+" • "+(index+1)+"/"+pages.size,rows,"tutorial",{null},{i->when(i){1->if(index==pages.lastIndex)done()else{index++;showStep()};2->if(index==0)done()else{index--;showStep()};3->done()}},{previous()})
        root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun previous(){if(index==0)done()else{index--;showStep()}}
    override fun onBackPressed(){MetroAudio.back(this);previous()}
}
