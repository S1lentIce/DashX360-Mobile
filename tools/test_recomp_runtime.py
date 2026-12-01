import pathlib
import struct
import subprocess
import tempfile
import unittest
from recomp_runtime import translate,fixture,ins,bc
class RuntimeTest(unittest.TestCase):
    def execute(self,code,harness):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)
            (p/"test.cpp").write_text(translate(code)+harness)
            subprocess.run(["c++","-std=c++17","-O2",str(p/"test.cpp"),"-o",str(p/"test")],check=True)
            subprocess.run([str(p/"test")],check=True)
    def test_loop_and_memory(self):
        self.execute(fixture(),"int main(){unsigned long long r[32]={};unsigned char m[4]={};return dash_runtime(r,m,4,128)==0&&r[3]==10&&r[4]==0&&r[5]==10&&m[3]==10&&m[0]==0?0:1;}")
    def test_endian(self):
        code=struct.pack(">3I",ins(36,3,0,0),ins(32,4,0,0),0x4e800020)
        self.execute(code,"int main(){unsigned long long r[32]={};r[3]=0x89abcdefULL;unsigned char m[4]={};return dash_runtime(r,m,4,32)==0&&r[4]==0x89abcdefULL&&m[0]==0x89&&m[1]==0xab&&m[2]==0xcd&&m[3]==0xef?0:1;}")
    def test_guard(self):
        self.execute(fixture(),"int main(){unsigned long long r[32]={};unsigned char m[4]={};if(dash_runtime(r,m,4,4)!=2)return 1;return dash_runtime(r,m,3,128)==1?0:2;}")
    def test_invalid_branch(self):
        for code in (struct.pack(">2I",0x48001000,0x4e800020),struct.pack(">2I",0,0x4e800020),struct.pack(">2I",bc(16,2,4),0x4e800020)):
            with self.assertRaises(ValueError):
                translate(code)
if __name__=="__main__":
    unittest.main()
