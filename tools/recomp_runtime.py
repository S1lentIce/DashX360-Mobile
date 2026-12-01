#!/usr/bin/env python3
"""Bounded ahead-of-time translator for synthetic PPC64 fixtures, not XEX."""
import struct
import argparse
from pathlib import Path

def sx(n,bits):
    return n-(1<<bits) if n&(1<<(bits-1)) else n

def ins(op,rt,ra,imm):
    return (op<<26)|(rt<<21)|(ra<<16)|(imm&65535)

def bc(bo,bi,disp):
    return (16<<26)|(bo<<21)|(bi<<16)|(disp&0xfffc)

def fixture():
    return struct.pack(">9I",ins(14,3,0,0),ins(14,4,0,5),ins(14,3,3,2),
                       ins(14,4,4,-1),ins(11,0,4,0),bc(4,2,-12),
                       ins(36,3,0,0),ins(32,5,0,0),0x4e800020)

def translate(code, symbol="dash_runtime", demo=False):
    if symbol not in ("dash_runtime","dash_demo"): raise ValueError("Invalid generated symbol")
    if not code or len(code)%4 or len(code)>4096:
        raise ValueError("Invalid synthetic block size")
    words=struct.unpack(">"+"I"*(len(code)//4),code)
    if words[-1]!=0x4e800020:
        raise ValueError("Expected final blr")
    out=["// Generated from synthetic PPC words. No host pointer conversion."]
    if demo: out.append('extern "C" int dash_demo_service(unsigned long long*,unsigned char*,unsigned long long);')
    out += [f'extern "C" int {symbol}(unsigned long long* r, unsigned char* mem, unsigned long long size, unsigned budget) {{',
         "  unsigned cr=0; unsigned long long ea=0;",
         "  if (!r || !mem) return 3;"]
    def target(i,disp):
        t=i*4+disp
        if t<0 or t>=len(code) or t%4:
            raise ValueError("Branch outside fixture")
        return f"L{t//4}"
    for i,w in enumerate(words):
        out.append(f"L{i}: if (!budget) return 2; --budget;")
        if w==0x4e800020:
            out.append("  return 0;");continue
        op,rt,ra,imm=w>>26,(w>>21)&31,(w>>16)&31,w&65535
        signed=sx(imm,16)
        off=signed&((1<<64)-1)
        base="0ULL" if ra==0 else f"r[{ra}]"
        if op in (14,15):
            val=(signed*(65536 if op==15 else 1))&((1<<64)-1)
            out.append(f"  r[{rt}] = {base} + {val}ULL;")
        elif op in (24,25,26,27):
            val=imm<<(16 if op in (25,27) else 0)
            oper="|" if op in (24,25) else "^"
            out.append(f"  r[{ra}] = r[{rt}] {oper} {val}ULL;")
        elif op==11 and rt==0: # cmpwi CR0 only, no XER/SO support
            # Compare sign-extended low 32 bits without implementation-defined signed casts.
            val=signed&0xffffffff
            out.append(f"  cr = (((r[{ra}] & 0xffffffffULL)^0x80000000ULL) < ({val}ULL^0x80000000ULL)) ? 8u : ((r[{ra}] & 0xffffffffULL)=={val}ULL ? 2u : 4u);")
        elif demo and op==31 and (w&0x7ff)==532:
            rb=(w>>11)&31
            out.append(f"  r[{rt}] = r[{ra}] + r[{rb}];")
        elif demo and op==28:
            out.append(f"  r[{ra}] = r[{rt}] & {imm}ULL; cr = r[{ra}] ? 4u : 2u;")
        elif demo and op==31 and rt==0 and (w&0x7ff)==0:
            rb=(w>>11)&31
            out.append(f"  cr = (((r[{ra}] & 0xffffffffULL)^0x80000000ULL) < ((r[{rb}] & 0xffffffffULL)^0x80000000ULL)) ? 8u : ((r[{ra}] & 0xffffffffULL)==(r[{rb}] & 0xffffffffULL) ? 2u : 4u);")
        elif demo and w==0x44000002: # private synthetic ABI, not Xbox kernel
            out.append("  if(dash_demo_service(r,mem,size)!=0) return 4;")
        elif op in (32,36): # lwz, stw
            out.append(f"  ea = {base} + {off}ULL;")
            out.append("  if ((ea & 3ULL) || ea > size || size-ea < 4) return 1;")
            if op==32:
                out.append(f"  r[{rt}] = ((unsigned long long)mem[ea]<<24)|((unsigned long long)mem[ea+1]<<16)|((unsigned long long)mem[ea+2]<<8)|mem[ea+3];")
            else:
                for j in range(4):
                    out.append(f"  mem[ea+{j}] = (unsigned char)(r[{rt}] >> {24-j*8});")
        elif op==18 and (w&3)==0: # relative b without link
            out.append(f"  goto {target(i,sx(w&0x03fffffc,26))};")
        elif op==16 and (w&3)==0 and rt in (4,12) and ra in (0,1,2): # CR0 LT/GT/EQ only
            cond=f"(cr & {8>>ra}u)"
            out.append(f"  if ({'!' if rt==4 else ''}{cond}) goto {target(i,sx(w&0xfffc,16))};")
        else:
            raise ValueError(f"Unsupported word {i}: {w:08x}")
    out.extend(["  return 3;","}",""])
    return "\n".join(out)

def main():
    p=argparse.ArgumentParser()
    p.add_argument("output",type=Path)
    args=p.parse_args()
    args.output.write_text(translate(fixture()))
if __name__=="__main__":
    main()
