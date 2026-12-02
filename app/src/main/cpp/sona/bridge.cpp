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

// Android has no built-in SDK HTTP stack. Forward the SDK's requests to Java HTTPS.
// The SDK owns the reply until exactly one sona_http_done, even after context close.
static JavaVM* java_vm=nullptr;
static jclass transport=nullptr;
static jmethodID enqueue=nullptr;
static void send_http(void*,const sona_http_request* rq,sona_http_reply* reply){
    if(!java_vm||!transport||!enqueue||!rq||!rq->url||!rq->method||rq->body_len>1024*1024){sona_http_done(reply,0,nullptr,0);return;}
    JNIEnv* e=nullptr;bool attached=false;
    if(java_vm->GetEnv(reinterpret_cast<void**>(&e),JNI_VERSION_1_6)!=JNI_OK){
        if(java_vm->AttachCurrentThread(&e,nullptr)!=JNI_OK){sona_http_done(reply,0,nullptr,0);return;}
        attached=true;
    }
    bool queued=false;
    if(e->PushLocalFrame(80)==0){
        int count=0;if(rq->headers)while(count<64&&rq->headers[count])++count;
        auto str=e->FindClass("java/lang/String");
        auto headers=e->NewObjectArray(count,str,nullptr);
        auto body=e->NewByteArray(static_cast<jsize>(rq->body_len));
        if(headers&&body&&!e->ExceptionCheck()){
            for(int i=0;i<count;i++){auto h=e->NewStringUTF(rq->headers[i]);e->SetObjectArrayElement(headers,i,h);e->DeleteLocalRef(h);}
            if(rq->body_len)e->SetByteArrayRegion(body,0,static_cast<jsize>(rq->body_len),reinterpret_cast<const jbyte*>(rq->body));
            auto method=e->NewStringUTF(rq->method);auto url=e->NewStringUTF(rq->url);
            if(!e->ExceptionCheck())queued=e->CallStaticBooleanMethod(transport,enqueue,reinterpret_cast<jlong>(reply),method,url,headers,body,static_cast<jint>(rq->timeout_ms));
        }
        if(e->ExceptionCheck()){e->ExceptionClear();queued=false;}
        e->PopLocalFrame(nullptr);
    }else if(e->ExceptionCheck())e->ExceptionClear();
    if(attached)java_vm->DetachCurrentThread();
    if(!queued)sona_http_done(reply,0,nullptr,0);
}
static const sona_http android_http{nullptr,send_http};
extern "C" JNIEXPORT void JNICALL
Java_com_zivvoz_dashx360_SonaTransport_complete(JNIEnv* e,jclass,jlong h,jint status,jbyteArray data){
    auto reply=reinterpret_cast<sona_http_reply*>(h);
    if(!reply)return;
    if(!data){sona_http_done(reply,status,nullptr,0);return;}
    const auto n=e->GetArrayLength(data);auto ptr=e->GetByteArrayElements(data,nullptr);
    if(!ptr){if(e->ExceptionCheck())e->ExceptionClear();sona_http_done(reply,0,nullptr,0);return;}
    sona_http_done(reply,status,ptr,n);e->ReleaseByteArrayElements(data,ptr,JNI_ABORT);
}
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
    const auto previous=s.manifest;const bool hadAvatar=s.avatar!=nullptr;
    if(s.avatar){sona_avatar_remove(s.avatar);s.avatar=nullptr;}
    sona_add_options opts;sona_add_defaults(&opts);
    opts.clip="idle";
    const auto r=sona_avatar_add(s.ctx,m.data(),&opts,&s.avatar);
    if(r==SONA_OK){s.manifest=m;s.framed=false;}
    else if(hadAvatar){sona_avatar_add(s.ctx,previous.data(),&opts,&s.avatar);s.framed=false;}
    return r;
}
static sona_result randomize(Studio& s,uint32_t style,uint32_t body=0){
    sona_random_options o;sona_random_defaults(&o);
    o.style=style;o.body=body;o.flags=SONA_RANDOM_NO_COSTUME|SONA_RANDOM_PLAIN;
    o.require=SONA_ITEM_STOCK;o.exclude=SONA_ITEM_AWARD|SONA_ITEM_MARKETPLACE;
    std::array<uint8_t,SONA_MANIFEST_BYTES> m{};
    auto r=sona_make_random(s.maker,++s.seed,&o,m.data(),nullptr);
    if(r!=SONA_OK)return r;
    return rebuild(s,m);
}
extern "C" JNIEXPORT jlong JNICALL
Java_com_zivvoz_dashx360_SonaBridge_create(JNIEnv* e,jobject,jbyteArray licence,jbyteArray catalogue,jbyteArray saved){
    if(!transport){
        e->GetJavaVM(&java_vm);auto local=e->FindClass("com/zivvoz/dashx360/SonaTransport");
        if(!local)return 0;
        transport=static_cast<jclass>(e->NewGlobalRef(local));e->DeleteLocalRef(local);
        if(!transport)return 0;
        enqueue=e->GetStaticMethodID(transport,"enqueue","(JLjava/lang/String;Ljava/lang/String;[Ljava/lang/String;[BI)Z");
        if(!enqueue){e->DeleteGlobalRef(transport);transport=nullptr;return 0;}
    }
    auto s=std::make_unique<Studio>();
    s->licence=bytes(e,licence,65536);
    auto cat=bytes(e,catalogue,16*1024*1024);
    if(s->licence.empty()||cat.empty()){fail(e,"SDK licence or catalogue missing");return 0;}
    sona_config cfg;sona_config_defaults(&cfg);
    cfg.app_id="dashx360-mobile";cfg.licence=s->licence.data();cfg.licence_len=s->licence.size();
    cfg.http=&android_http;
    cfg.flags=SONA_CFG_APP_BEHAVIOUR;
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
    if(command==17||command==18){auto r=randomize(*s,SONA_STYLE_CASUAL,command==17?1:2);return e->NewStringUTF(r==SONA_OK?"New avatar queued":sona_result_name(r));}
    if(command>=19&&command<=21){
        sona_manifest m{};auto r=sona_manifest_parse(s->manifest.data(),&m);
        const uint32_t skin[]={0xfff5c59e,0xffdfac7b,0xffb57b53,0xff875139,0xff593923};
        const uint32_t hair[]={0xff33241a,0xff211d19,0xffb98c4c,0xff8d4c32};
        const uint32_t eyes[]={0xff533722,0xff53758d,0xff497b51,0xff84765c};
        const auto slot=command==19?0u:(command==20?1u:3u);
        uint32_t colour=command==19?skin[++s->seed%5]:(command==20?hair[++s->seed%4]:eyes[++s->seed%4]);
        if(r==SONA_OK)r=sona_manifest_set_colour(&m,slot,colour);
        std::array<uint8_t,SONA_MANIFEST_BYTES> next{};if(r==SONA_OK)r=sona_manifest_write(&m,next.data());if(r==SONA_OK)r=rebuild(*s,next);
        return e->NewStringUTF(r==SONA_OK?"Colour queued":sona_result_name(r));
    }
    if(command<4||command>16)return e->NewStringUTF("Unsupported action");
    const uint32_t sections[]={SONA_SECTION_SHIRT,SONA_SECTION_TROUSERS,SONA_SECTION_SHOES,SONA_SECTION_HAIR,SONA_SECTION_HEADWEAR,SONA_SECTION_GLASSES,SONA_SECTION_EYES,SONA_SECTION_EYEBROWS,SONA_SECTION_MOUTH,SONA_SECTION_FACIAL_HAIR,SONA_SECTION_CHIN,SONA_SECTION_NOSE,SONA_SECTION_EARS};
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
