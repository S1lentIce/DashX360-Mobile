#!/usr/bin/env python3
"""Original synthetic PPC grid game."""
import struct
from pathlib import Path
import sys
from recomp_runtime import translate, ins, bc
def add(rt,ra,rb): return 31<<26|rt<<21|ra<<16|rb<<11|266<<1
def cmpw(ra,rb): return 31<<26|ra<<16|rb<<11
def demo_fixture():
    words=[add(3,3,5),add(4,4,6),ins(28,3,3,15),ins(28,4,4,15),
           cmpw(3,7),bc(4,2,32),cmpw(4,8),bc(4,2,24),
           ins(14,9,9,1),ins(14,7,7,5),ins(28,7,7,15),ins(14,8,8,7),ins(28,8,8,15),
           ins(14,0,0,1),0x44000002,0x4e800020]
    return struct.pack(">"+"I"*len(words),*words)
if __name__=="__main__":
    Path(sys.argv[1]).write_text(translate(demo_fixture(),"dash_demo",demo=True))
