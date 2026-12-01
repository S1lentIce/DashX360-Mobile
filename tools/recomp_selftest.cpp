#include <jni.h>
extern "C" int dash_runtime(unsigned long long*,unsigned char*,unsigned long long,unsigned);
extern "C" JNIEXPORT jint JNICALL Java_com_zivvoz_dashx360_RecompSelfTest_runNative(JNIEnv*,jobject){
    unsigned long long r[32]={}; unsigned char mem[4]={};
    int status=dash_runtime(r,mem,4,128);
    if(status!=0)return 10+status;
    if(r[3]!=10||r[4]!=0||r[5]!=10||mem[0]!=0||mem[3]!=10)return 20;
    if(dash_runtime(r,mem,4,4)!=2)return 21;
    if(dash_runtime(r,mem,3,128)!=1)return 22;
    return 0;
}

extern "C" int dash_demo(unsigned long long*,unsigned char*,unsigned long long,unsigned);
extern "C" JNIEXPORT jintArray JNICALL Java_com_zivvoz_dashx360_RecompDemo_stepNative(JNIEnv* env,jobject,jint x,jint y,jint tx,jint ty,jint score,jint dx,jint dy){
    if(x<0||x>15||y<0||y>15||tx<0||tx>15||ty<0||ty>15||score<0||score>1000000||dx< -1||dx>1||dy< -1||dy>1)return nullptr;
    unsigned long long r[32]={};unsigned char mem[256]={};
    r[3]=x;r[4]=y;r[5]=(unsigned long long)dx;r[6]=(unsigned long long)dy;r[7]=tx;r[8]=ty;r[9]=score;
    if(dash_demo(r,mem,256,128)!=0)return nullptr;
    jint result[261]={(jint)r[3],(jint)r[4],(jint)r[7],(jint)r[8],(jint)r[9]};
    for(int i=0;i<256;++i)result[i+5]=mem[i];
    auto a=env->NewIntArray(261);if(a)env->SetIntArrayRegion(a,0,261,result);return a;
}
