import pathlib,subprocess,tempfile,unittest
from recomp_demo import demo_fixture
from recomp_runtime import translate
class DemoTest(unittest.TestCase):
    def test_guest_logic(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d);(p/"demo.cpp").write_text(translate(demo_fixture(),"dash_demo",demo=True))
            (p/"main.cpp").write_text('extern "C" int dash_demo(unsigned long long*,unsigned char*,unsigned long long,unsigned); int main(){unsigned long long r[32]={}; unsigned char m[256]={};r[3]=15;r[4]=0;r[5]=1;r[7]=0;r[8]=0;if(dash_demo(r,m,256,128)||r[3]!=0||r[9]!=1||r[7]!=5||r[8]!=7||m[0]!=2||m[117]!=1)return 1;r[5]=~0ULL;if(dash_demo(r,m,256,128)||r[3]!=15||r[9]!=1)return 2;return 0;}')
            subprocess.run(["c++","-std=c++17","-O2",str(p/"demo.cpp"),str(p/"main.cpp"),"tools/recomp_demo_service.cpp","-o",str(p/"demo")],check=True)
            subprocess.run([str(p/"demo")],check=True)
if __name__=="__main__":unittest.main()
