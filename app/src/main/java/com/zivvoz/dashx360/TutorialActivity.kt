package com.zivvoz.dashx360
import android.app.Activity
import android.os.Bundle
import android.view.*
import android.graphics.*
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import java.util.Locale

/** Interactive, original console-style onboarding; no network needed. */
class TutorialActivity:Activity(){
    private val pt=Locale.getDefault().language=="pt"
    private fun t(a:String,b:String)=if(pt)a else b
    private data class Step(val title:String,val subtitle:String,val body:String,val icon:String)
    private val steps get()=listOf(
        Step(t("Bem-vindo ao DashX360","Welcome to DashX360"),t("Sua experiência Xbox 360","Your Xbox 360 experience"),t("Explore uma interface inspirada no console. Seus jogos e configurações ficam sob seu controle.","Explore a console-inspired dashboard. Your games and settings remain under your control."),"gamepad"),
        Step(t("Explore o dashboard","Explore the dashboard"),t("Experimente deslizar","Try swiping"),t("Deslize horizontalmente na demonstração para trocar de aba. Toque nos tiles para selecionar.","Swipe horizontally in the demo to change tabs. Tap a tile to select it."),"right"),
        Step(t("Controle na palma da mão","Controls at your fingertips"),t("Experimente os botões","Try the buttons"),t("A seleciona, B retorna, X abre ações e Y abre o Guide ou filtros, dependendo da tela.","A selects, B returns, X opens actions and Y opens Guide or filters, depending on the screen."),"gamepad"),
        Step(t("Sua biblioteca, suas regras","Your library, your choice"),t("Selecione seus jogos","Choose your games"),t("Toque nos títulos de exemplo para simular a seleção. A biblioteca real começa com suas escolhas, não com todos os APKs.","Tap sample titles to simulate selection. The real library uses your choices, not every APK."),"disc"),
        Step(t("Encontre ports nativos","Discover native ports"),t("Recomp Marketplace","Recomp Marketplace"),t("Veja a versão, os requisitos e os arquivos originais necessários. O APK do port é separado dos dados do jogo.","Check version, requirements and required original files. The port APK is separate from game data."),"insert"),
        Step(t("Jogue seus discos","Play your discs"),t("Drive virtual e desempenho","Virtual drive and performance"),t("Importe seus próprios ISO, XEX ou ZAR. Use o modo de desempenho e compare resultados; a emulação é experimental.","Import your own ISO, XEX or ZAR. Use performance settings and compare results; emulation is experimental."),"disc"),
        Step(t("Perfil e avatares","Profile and avatars"),t("Personalize sua experiência","Personalize your experience"),t("Seu perfil local funciona offline. O Xbox Live exige autorização do aplicativo e os avatares 3D usam o editor web até o SDK nativo estar disponível.","Your local profile works offline. Xbox Live requires app authorization; 3D avatars use the web editor until the native SDK is available."),"settings"),
        Step(t("Pronto para começar","Ready to play"),t("Tudo em um só lugar","Everything in one place"),t("Abra as configurações para escolher tema, sons, recursos e atualizações. Você pode rever este tutorial quando quiser.","Open settings for theme, audio, resources and updates. Replay this tutorial any time."),"play")
    )
    private var index=0
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;index=state?.getInt("step",0)?.coerceIn(0,steps.lastIndex)?:0;setContentView(Wizard().apply{requestFocus()})}
    override fun onSaveInstanceState(out:Bundle){out.putInt("step",index);super.onSaveInstanceState(out)}
    private fun done(){getSharedPreferences("upstream",0).edit().putBoolean("tutorial_seen_v1",true).putBoolean("tutorial_seen_v2",true).apply();finish()}
    private fun previous(v:Wizard){if(index>0){index--;v.refresh()}else done()}
    private fun next(v:Wizard){if(index==steps.lastIndex)done()else{index++;v.refresh()}}
    override fun onBackPressed(){MetroAudio.back(this);val v=findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as? Wizard;if(v!=null)previous(v)else done()}
    private inner class Wizard:View(this@TutorialActivity){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        private var scale=1f;private var ox=0f;private var oy=0f
        private var alpha=1f;private var anim:ValueAnimator?=null
        private var downX=0f;private var downY=0f;private var valid=false
        private var focus=1;private var demoTab=1;private var demoTile=0;private var demoButton="A";private val chosen=booleanArrayOf(false,false,false)
        private var demoMessage=""
        init{isFocusableInTouchMode=true;isClickable=true;contentDescription="DashX360 interactive tutorial"}
        fun refresh(){focus=1;demoMessage="";anim?.cancel();anim=ValueAnimator.ofFloat(0f,1f).apply{duration=220;interpolator=DecelerateInterpolator();addUpdateListener{alpha=it.animatedValue as Float;invalidate()};start()};invalidate()}
        private fun rect(c:Canvas,r:RectF,col:Int){p.color=col;c.drawRect(r,p)}
        private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,col:Int=Color.WHITE){p.color=col;p.textSize=size;p.typeface=Typeface.create("sans-serif-light",0);c.drawText(s,x,y,p)}
        private fun wrap(c:Canvas,s:String,x:Float,y:Float,w:Float,size:Float,col:Int=Color.WHITE){
            var line="";var yy=y;p.textSize=size;p.typeface=Typeface.create("sans-serif-light",0)
            for(word in s.split(" ")){val n=if(line.isEmpty())word else "$line $word";if(p.measureText(n)>w&&line.isNotEmpty()){text(c,line,x,yy,size,col);line=word;yy+=size*1.35f}else line=n};if(line.isNotEmpty())text(c,line,x,yy,size,col)
        }
        private fun tile(c:Canvas,r:RectF,label:String,icon:String,active:Boolean){
            rect(c,RectF(r.left+4,r.top+5,r.right+4,r.bottom+5),0x44000000);rect(c,r,if(active)0xff028d02.toInt()else 0xff526062.toInt())
            MetroIcons.draw(c,p,icon,r.centerX()-23f,r.top+15f,46f,Color.WHITE);wrap(c,label,r.left+12,r.bottom-35f,r.width()-24,20f)
        }
        override fun onDraw(c:Canvas){
            scale=minOf(width/1280f,height/720f).coerceAtLeast(.01f);ox=(width-1280*scale)/2;oy=(height-720*scale)/2
            p.shader=LinearGradient(0f,0f,width.toFloat(),height.toFloat(),intArrayOf(0xff172c20.toInt(),0xff44564b.toInt(),0xff8c9894.toInt()),null,Shader.TileMode.CLAMP);c.drawRect(0f,0f,width.toFloat(),height.toFloat(),p);p.shader=null
            c.save();c.translate(ox,oy);c.scale(scale,scale)
            text(c,"DashX360   /   "+t("primeiros passos","getting started"),82f,68f,25f,0xffcad7cf.toInt())
            text(c,"0"+(index+1)+" / 0"+steps.size,1100f,68f,25f)
            val step=steps[index];c.save();c.translate((1-alpha)*30f,0f)
            text(c,step.title,82f,147f,45f);text(c,step.subtitle,84f,193f,25f,0xff9bdb78.toInt())
            wrap(c,step.body,84f,252f,490f,28f)
            rect(c,RectF(625f,176f,1190f,565f),0xff263532.toInt())
            when(index){
                1->{val tabs=listOf("home","social","games");tabs.forEachIndexed{i,s->text(c,s,656f+i*158,220f,24f,if(i==demoTab)Color.WHITE else 0xffa3afaa.toInt())};for(i in 0..2)tile(c,RectF(652f+i*173,249f,813f+i*173,449f),listOf("My Games","Marketplace","Settings")[i],listOf("disc","insert","settings")[i],i==demoTile);text(c,t("Deslize aqui","Swipe here"),655f,520f,21f,0xffa8d59a.toInt())}
                2->{val keys=listOf("A","B","X","Y");val cols=listOf(0xff68b648.toInt(),0xffcb4140.toInt(),0xff2d86c7.toInt(),0xffd9b52b.toInt());keys.forEachIndexed{i,k->val x=704f+i*135;p.color=cols[i];c.drawCircle(x,329f,42f,p);text(c,k,x-13,344f,40f);if(k==demoButton){p.style=Paint.Style.STROKE;p.strokeWidth=4f;p.color=Color.WHITE;c.drawCircle(x,329f,49f,p);p.style=Paint.Style.FILL}};wrap(c,demoMessage.ifEmpty{t("Toque em A, B, X ou Y","Tap A, B, X or Y")},657f,456f,500f,25f)}
                3->{listOf("Game 01","Game 02","Game 03").forEachIndexed{i,label->val y=218f+i*94;rect(c,RectF(653f,y,1164f,y+80),if(chosen[i])0xff028d02.toInt()else 0xff526062.toInt());MetroIcons.draw(c,p,if(chosen[i])"star" else "gamepad",675f,y+20,38f,Color.WHITE);text(c,label,744f,y+48,28f)};text(c,chosen.count{it}.toString()+" / 3 "+t("selecionados","selected"),655f,536f,22f)}
                4->{tile(c,RectF(651f,214f,894f,430f),"Most Wanted","gamepad",true);tile(c,RectF(910f,214f,1164f,315f),"All ports","disc",false);tile(c,RectF(910f,330f,1164f,430f),"Requirements","info",false);wrap(c,t("APK + arquivos do seu jogo","APK + your own game files"),655f,478f,500f,23f)}
                else->{MetroIcons.draw(c,p,step.icon,810f,239f,190f,0xffa3d77d.toInt());wrap(c,step.subtitle,660f,486f,495f,26f)}
            }
            c.restore()
            for(i in steps.indices)rect(c,RectF(84f+i*138,592f,208f+i*138,599f),if(i<=index)0xff8bd65d.toInt()else 0xff65756d.toInt())
            val labels=listOf(if(index==0)t("Pular","Skip")else t("Anterior","Previous"),if(index==steps.lastIndex)t("Concluir","Finish")else t("Continuar","Continue"),t("Sair do tutorial","Exit tutorial"))
            val xs=listOf(82f,435f,788f)
            labels.forEachIndexed{i,label->val r=RectF(xs[i],630f,xs[i]+338f,692f);rect(c,r,if(i==focus)0xff028d02.toInt()else 0xff43534a.toInt());text(c,label,r.left+20,r.top+40,25f)}
            c.restore()
        }
        private fun perform(i:Int){when(i){0->previous(this);1->next(this);2->done()}}
        private fun sample(x:Float,y:Float){when(index){
            1->{if(y<240)demoTab=((x-652)/158).toInt().coerceIn(0,2)else demoTile=((x-652)/173).toInt().coerceIn(0,2)}
            2->{val i=((x-636)/135).toInt().coerceIn(0,3);demoButton=listOf("A","B","X","Y")[i];demoMessage=listOf(t("Selecionar","Select"),t("Voltar","Back"),t("Ações do jogo","Game actions"),t("Guide / filtros","Guide / filters"))[i];if(i==1)MetroAudio.back(this@TutorialActivity)}
            3->{val i=((y-218)/94).toInt().coerceIn(0,2);chosen[i]=!chosen[i]}
        };invalidate()}
        override fun onKeyDown(code:Int,event:KeyEvent):Boolean{when(code){
            KeyEvent.KEYCODE_DPAD_LEFT->focus=(focus-1).coerceAtLeast(0);KeyEvent.KEYCODE_DPAD_RIGHT->focus=(focus+1).coerceAtMost(2)
            KeyEvent.KEYCODE_BUTTON_L1->previous(this);KeyEvent.KEYCODE_BUTTON_R1->next(this)
            KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->if(event.repeatCount==0)perform(focus)
            KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BACK->{MetroAudio.back(this@TutorialActivity);previous(this)}
            else->return super.onKeyDown(code,event)};invalidate();return true}
        override fun onTouchEvent(e:MotionEvent):Boolean{
            val x=(e.x-ox)/scale;val y=(e.y-oy)/scale
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{downX=x;downY=y;valid=true}
                MotionEvent.ACTION_CANCEL->valid=false
                MotionEvent.ACTION_UP->if(valid){valid=false
                    if(downX in 625f..1190f&&downY in 176f..565f&&index==1&&kotlin.math.abs(x-downX)>50){demoTab=(demoTab+if(x<downX)1 else -1).coerceIn(0,2);invalidate()}
                    else if(kotlin.math.abs(x-downX)<40&&kotlin.math.abs(y-downY)<40){if(y in 630f..692f){val i=((x-82)/353).toInt();if(x>=82&&i in 0..2){focus=i;perform(i)}}else if(x in 652f..1164f&&y in 200f..540f)sample(x,y)}
                }
            };return true
        }
        override fun onDetachedFromWindow(){anim?.cancel();super.onDetachedFromWindow()}
    }
}
