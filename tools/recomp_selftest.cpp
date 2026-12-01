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
