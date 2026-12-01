#!/usr/bin/env python3
import pathlib
import subprocess
import tempfile
import unittest
import struct
from recomp_lab import translate

def block(*words):
    return struct.pack(">" + "I"*len(words), *words)

def ins(op, rt, ra, imm):
    return op<<26 | rt<<21 | ra<<16 | (imm&65535)

class RecompTest(unittest.TestCase):
    def test_execution(self):
        code = block(ins(14,3,0,7),ins(14,3,3,-2),ins(24,3,3,16),ins(15,4,0,-1),ins(26,4,4,1),0x4e800020)
        source = translate(code)
        harness = 'int main(){unsigned long long r[32]={};return dash_recomp(r)==21ULL && r[4]==0xffffffffffff0001ULL ? 0:1;}'
        with tempfile.TemporaryDirectory() as d:
            path=pathlib.Path(d)
            (path/"test.cpp").write_text(source+harness)
            subprocess.run(["c++","-std=c++17","-O2",str(path/"test.cpp"),"-o",str(path/"test")],check=True)
            subprocess.run([str(path/"test")],check=True)
    def test_reject(self):
        for bad in (b"",b"123",block(0),block(0,0x4e800020),block(0x4e800020,0x4e800020)):
            with self.assertRaises(ValueError):
                translate(bad)
if __name__ == "__main__":
    unittest.main()
