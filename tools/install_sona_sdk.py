#!/usr/bin/env python3
"""Prepare the owner's exact licensed SDK for local Android builds. Never commits files."""
import hashlib
import json
import shutil
import sys
import zipfile
from pathlib import Path

EXPECTED = "8aa20d48aa841c8c0f575bd170362f6441d94a8d6108461b8f3455d6482cbcc1"
PREFIX = "360sona-native-sdk-1.2.0-android/"
ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / "app" / "sona-sdk"
FILES = {
    "include/sona.h": "include/sona.h",
    "lib/arm64-v8a/libsona.so": "lib/arm64-v8a/libsona.so",
    "lib/x86_64/libsona.so": "lib/x86_64/libsona.so",
    "sona-licence.json": "assets/sona/sona-licence.json",
    "data/sona-catalogue.bin": "assets/sona/sona-catalogue.bin",
    "LICENSE.txt": "assets/sona/LICENSE.txt",
    "THIRD-PARTY.txt": "assets/sona/THIRD-PARTY.txt",
}
def main():
    if len(sys.argv) not in (2, 3) or (len(sys.argv)==3 and sys.argv[2]!="--authenticated-download"):
        raise SystemExit("Usage: python tools/install_sona_sdk.py <licensed SDK zip> [--authenticated-download]")
    source = Path(sys.argv[1])
    if source.stat().st_size > 32 * 1024 * 1024 or (len(sys.argv)==2 and hashlib.sha256(source.read_bytes()).hexdigest() != EXPECTED):
        raise SystemExit("SDK hash differs from the reviewed owner package; do not install.")
    if DEST.exists():
        raise SystemExit("app/sona-sdk already exists. Back it up outside Git before replacing.")
    tmp = DEST.with_name("sona-sdk.tmp")
    if tmp.exists():
        raise SystemExit("Remove the incomplete sona-sdk.tmp directory first.")
    with zipfile.ZipFile(source) as z:
        licence = json.loads(z.read(PREFIX+"sona-licence.json"))
        if licence.get("app") != "dashx360-mobile" or licence.get("version") != "1.2.0" or not {"android-arm64","android-x64"}.issubset(licence.get("platforms", [])):
            raise SystemExit("Incorrect licensed app or SDK version.")
        try:
            for src,dst in FILES.items():
                path=tmp/dst
                path.parent.mkdir(parents=True,exist_ok=True)
                info=z.getinfo(PREFIX+src)
                if info.file_size<=0 or info.file_size>16*1024*1024:raise SystemExit("Unexpected SDK file size")
                path.write_bytes(z.read(info))
            tmp.rename(DEST)
        finally:
            if tmp.exists():shutil.rmtree(tmp)
    print("SDK installed locally. Build with -PdashSona=true; do not commit app/sona-sdk.")
if __name__ == "__main__":main()
