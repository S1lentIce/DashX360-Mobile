#include <jni.h>
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include <array>
#include <algorithm>
#include <cstdint>
#include <cstring>
#include <memory>
#include <vector>
#include <chrono>
#include "sona.h"

// All SDK and GL calls run on GLSurfaceView's single GL owner thread.
// No exported textures, geometry, animations or item files.
struct Studio {
    sona_ctx* ctx=nullptr;
    sona_renderer* renderer=nullptr;
    sona_catalogue* cat=nullptr;
    sona_maker* maker=nullptr;
    sona_avatar* avatar=nullptr;
    std::array<uint8_t, SONA_MANIFEST_BYTES> manifest{};
    std::array<uint32_t, SONA_SECTION_COUNT> offsets{};
    std::vector<uint8_t> licence;
    sona_view view{};
    bool framed=false;
    bool authorized=false;
    int fatal=0;
    uint32_t seed=static_cast<uint32_t>(std::chrono::steady_clock::now().time_since_epoch().count());
    ~Studio() {
        if(renderer)sona_renderer_destroy(renderer);
        if(avatar)sona_avatar_remove(avatar);
        if(maker)sona_maker_free(maker);
        if(cat)sona_catalogue_free(cat);
        if(ctx)sona_close(ctx);
    }
};
static Studio* get(jlong h){return reinterpret_cast<Studio*>(h);}
static void* proc(const char* n){
    auto f=eglGetProcAddress(n);
    if(f)return reinterpret_cast<void*>(f);
    static void* lib=dlopen("libGLESv3.so",RTLD_NOW|RTLD_LOCAL);
    return lib?dlsym(lib,n):nullptr;
}
static void fail(JNIEnv* e,const char* msg){e->ThrowNew(e->FindClass("java/lang/IllegalStateException"),msg);}
static std::vector<uint8_t> bytes(JNIEnv* e,jbyteArray a,int cap){
    if(!a)return {};
    const auto n=e->GetArrayLength(a);
    if(n<=0||n>cap)return {};
    std::vector<uint8_t> v(n);
    e->GetByteArrayRegion(a,0,n,reinterpret_cast<jbyte*>(v.data()));
    return v;
}
static sona_result rebuild(Studio& s,const std::array<uint8_t,SONA_MANIFEST_BYTES>& m){
    if(s.avatar){sona_avatar_remove(s.avatar);s.avatar=nullptr;}
    sona_add_options opts;sona_add_defaults(&opts);
    opts.clip="idle";
    const auto r=sona_avatar_add(s.ctx,m.data(),&opts,&s.avatar);
    if(r==SONA_OK){s.manifest=m;s.framed=false;}
    return r;
}
static sona_result randomize(Studio& s,uint32_t style){
    sona_random_options o;sona_random_defaults(&o);
    o.style=style;o.flags=SONA_RANDOM_NO_COSTUME|SONA_RANDOM_PLAIN;
    o.require=SONA_ITEM_STOCK;o.exclude=SONA_ITEM_AWARD|SONA_ITEM_MARKETPLACE;
    std::array<uint8_t,SONA_MANIFEST_BYTES> m{};
    auto r=sona_make_random(s.maker,++s.seed,&o,m.data(),nullptr);
    if(r!=SONA_OK)return r;
    return rebuild(s,m);
}
extern "C" JNIEXPORT jlong JNICALL
Java_com_zivvoz_dashx360_SonaBridge_create(JNIEnv* e,jobject,jbyteArray licence,jbyteArray catalogue,jbyteArray saved){
    auto s=std::make_unique<Studio>();
    s->licence=bytes(e,licence,65536);
    auto cat=bytes(e,catalogue,16*1024*1024);
    if(s->licence.empty()||cat.empty()){fail(e,"SDK licence or catalogue missing");return 0;}
    sona_config cfg;sona_config_defaults(&cfg);
    cfg.app_id="dashx360-mobile";cfg.licence=s->licence.data();cfg.licence_len=s->licence.size();
    cfg.source_count=1;cfg.sources[0].kind=SONA_SOURCE_GATE;cfg.sources[0].location=nullptr;
    cfg.max_avatars=1;cfg.worker_threads=2;cfg.face_size=256;
    cfg.budget.assets=64*1024*1024;cfg.budget.clips=16*1024*1024;
    auto r=sona_open(&cfg,&s->ctx);
    if(r!=SONA_OK){fail(e,sona_result_name(r));return 0;}
    r=sona_catalogue_load_memory(s->ctx,cat.data(),cat.size(),&s->cat);
    if(r==SONA_OK)r=sona_maker_create(s->ctx,s->cat,&s->maker);
    if(r!=SONA_OK){fail(e,sona_result_name(r));return 0;}
    sona_device_desc dev{};dev.backend=SONA_BACKEND_GLES;dev.u.gl.get_proc=proc;
    r=sona_renderer_create(s->ctx,&dev,&s->renderer);
    if(r!=SONA_OK){fail(e,sona_result_name(r));return 0;}
    sona_view_defaults(&s->view);
    auto prior=bytes(e,saved,SONA_MANIFEST_BYTES);
    sona_manifest parsed{};
    if(prior.size()==SONA_MANIFEST_BYTES&&sona_manifest_parse(prior.data(),&parsed)==SONA_OK&&parsed.valid){
        std::array<uint8_t,SONA_MANIFEST_BYTES> m{};
        std::copy(prior.begin(),prior.end(),m.begin());
        r=rebuild(*s,m);
    }else r=randomize(*s,SONA_STYLE_CASUAL);
    if(r!=SONA_OK){fail(e,sona_result_name(r));return 0;}
    return reinterpret_cast<jlong>(s.release());
}
extern "C" JNIEXPORT jint JNICALL
Java_com_zivvoz_dashx360_SonaBridge_frame(JNIEnv*,jobject,jlong h,jint w,jint height,jfloat dt,jfloat yaw,jfloat zoom){
    auto s=get(h);if(!s||w<=0||height<=0)return SONA_E_ARGUMENT;
    glBindFramebuffer(GL_FRAMEBUFFER,0);glViewport(0,0,w,height);
    glClearColor(.20f,.26f,.25f,1);glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
    if(s->fatal)return s->fatal;
    s->view.width=w;s->view.height=height;
    auto r=sona_update(s->ctx,std::clamp(static_cast<double>(dt),0.0,0.1),&s->view,nullptr);
    if(r<0)return r;
    sona_event event{};
    while(sona_poll_event(s->ctx,&event)){
        if(event.type==SONA_EVENT_LICENCE_OK)s->authorized=true;
        if(event.type==SONA_EVENT_ERROR||event.type==SONA_EVENT_FAILED){s->fatal=event.code<0?event.code:SONA_E_CONTEXT;return s->fatal;}
    }
    if(!s->avatar)return SONA_E_NOT_READY;
    const auto st=sona_avatar_state_of(s->avatar);
    if(st==SONA_AVATAR_FAILED)return SONA_E_MANIFEST;
    if(st!=SONA_AVATAR_READY)return s->authorized?1:2;
    if(!s->framed){sona_camera_preset(s->avatar,SONA_PRESET_FULL,&s->view);s->framed=true;}
    sona_placement place{};place.scale=1.f;place.turn_deg=yaw;
    sona_avatar_move(s->avatar,&place,0.f);
    s->view.fov_deg=std::clamp(28.65/static_cast<double>(zoom),15.0,55.0);
    sona_target target{};target.width=w;target.height=height;target.u.gl.framebuffer=0;
    sona_draw_options draw{};draw.clear[0]=.20f;draw.clear[1]=.26f;draw.clear[2]=.25f;draw.clear[3]=1.f;
    // Keep the renderer's attribution badge enabled.
    r=sona_draw(s->renderer,&s->view,&target,&draw);
    return r==SONA_OK?0:(r==SONA_PENDING?1:r);
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_zivvoz_dashx360_SonaBridge_edit(JNIEnv* e,jobject,jlong h,jint command){
    auto s=get(h);
    if(!s||s->fatal||!s->avatar||sona_avatar_state_of(s->avatar)!=SONA_AVATAR_READY)
        return e->NewStringUTF("Avatar not ready");
    if(command==0||command==1||command==2||command==3){
        const uint32_t styles[]={SONA_STYLE_CASUAL,SONA_STYLE_SMART,SONA_STYLE_SPORTY,SONA_STYLE_ANY};
        const auto r=randomize(*s,styles[command]);return e->NewStringUTF(r==SONA_OK?"New outfit queued":sona_result_name(r));
    }
    if(command<4||command>9)return e->NewStringUTF("Unsupported action");
    const uint32_t sections[]={SONA_SECTION_SHIRT,SONA_SECTION_TROUSERS,SONA_SECTION_SHOES,SONA_SECTION_HAIR,SONA_SECTION_HEADWEAR,SONA_SECTION_GLASSES};
    const auto section=sections[command-4];
    sona_manifest m{};
    if(sona_manifest_parse(s->manifest.data(),&m)!=SONA_OK)return e->NewStringUTF("Invalid appearance");
    sona_catalogue_query q{};q.section=section;q.gender=m.gender;
    q.require=SONA_ITEM_OFFERED|SONA_ITEM_STOCK;q.exclude=SONA_ITEM_HIDDEN|SONA_ITEM_NOT_PICKABLE|SONA_ITEM_MARKETPLACE|SONA_ITEM_AWARD;
    uint32_t index=0,total=0;
    auto r=sona_catalogue_search(s->cat,&q,&index,1,&total);
    if(r!=SONA_OK||total==0)return e->NewStringUTF("No stock items in this category");
    q.offset=s->offsets[section]++%total;
    r=sona_catalogue_search(s->cat,&q,&index,1,&total);
    sona_item_info item{};
    if(r==SONA_OK)r=sona_catalogue_get(s->cat,index,&item);
    const uint32_t colors[3]={0xffffffff,0xffffffff,0xffffffff};
    if(r==SONA_OK)r=sona_manifest_wear(&m,&item.guid,colors,0);
    std::array<uint8_t,SONA_MANIFEST_BYTES> next{};
    if(r==SONA_OK)r=sona_manifest_write(&m,next.data());
    if(r==SONA_OK)r=rebuild(*s,next);
    // Avoid returning provider UTF-8 strings via JNI's modified UTF-8 API.
    return e->NewStringUTF(r==SONA_OK?"Stock item queued":sona_result_name(r));
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_zivvoz_dashx360_SonaBridge_save(JNIEnv* e,jobject,jlong h){
    auto s=get(h);
    if(!s||s->fatal||!s->avatar||sona_avatar_state_of(s->avatar)!=SONA_AVATAR_READY)return nullptr;
    auto a=e->NewByteArray(SONA_MANIFEST_BYTES);
    if(a)e->SetByteArrayRegion(a,0,SONA_MANIFEST_BYTES,reinterpret_cast<const jbyte*>(s->manifest.data()));
    return a;
}
extern "C" JNIEXPORT void JNICALL
Java_com_zivvoz_dashx360_SonaBridge_close(JNIEnv*,jobject,jlong h,jboolean lost){
    auto s=get(h);if(!s)return;
    if((lost||eglGetCurrentContext()==EGL_NO_CONTEXT)&&s->renderer)sona_renderer_lost(s->renderer);
    delete s;
}
