// Original bounded graphics service; no real Xbox kernel exports.
extern "C" int dash_demo_service(unsigned long long* r,unsigned char* mem,unsigned long long size){
    if(r[0]!=1 || size<256 || r[3]>15 || r[4]>15 || r[7]>15 || r[8]>15)return 1;
    for(unsigned i=0;i<256;++i)mem[i]=0;
    mem[r[8]*16+r[7]]=1;mem[r[4]*16+r[3]]=2;
    return 0;
}
