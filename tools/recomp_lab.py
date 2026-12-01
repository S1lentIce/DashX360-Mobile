#!/usr/bin/env python3
"""Small fail-closed PPC64 basic-block translator. Synthetic fixtures only.
No XEX parsing, runtime, memory, graphics, or game loading.
"""
import argparse
import struct
from pathlib import Path

def translate(code: bytes) -> str:
    if not code or len(code) % 4 or len(code) > 4096:
        raise ValueError("Expected 1..1024 aligned big-endian instructions")
    words = struct.unpack(">" + "I" * (len(code) // 4), code)
    if words[-1] != 0x4E800020:
        raise ValueError("Expected final blr")
    lines = ['extern "C" unsigned long long dash_recomp(unsigned long long* r) {']
    for i, w in enumerate(words[:-1]):
        op, rt, ra, imm = w >> 26, (w >> 21) & 31, (w >> 16) & 31, w & 65535
        signed = imm if imm < 32768 else imm - 65536
        base = "0ULL" if ra == 0 else f"r[{ra}]"
        if op in (14, 15):
            val = (signed * (65536 if op == 15 else 1)) & ((1 << 64) - 1)
            lines.append(f"  r[{rt}] = {base} + {val}ULL;")
        elif op in (24, 25, 26, 27):
            val = imm << (16 if op in (25, 27) else 0)
            oper = "|" if op in (24, 25) else "^"
            lines.append(f"  r[{ra}] = r[{rt}] {oper} {val}ULL;")
        else:
            raise ValueError(f"Unsupported opcode at word {i}: {w:08x}")
    lines += ["  return r[3];", "}", ""]
    return "\n".join(lines)

def main():
    p = argparse.ArgumentParser()
    p.add_argument("input", type=Path)
    p.add_argument("output", type=Path)
    args = p.parse_args()
    if args.input.stat().st_size > 4096:
        p.error("Input exceeds 4096 bytes")
    try:
        source = translate(args.input.read_bytes())
    except ValueError as exc:
        p.error(str(exc))
    args.output.write_text(source)

if __name__ == "__main__":
    main()
