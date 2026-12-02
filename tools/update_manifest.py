import os, json, hashlib
from pathlib import Path
p=Path(os.environ["APK"])
print(json.dumps({"schema":2,"sizeBytes":p.stat().st_size,"versionName":os.environ["VERSION"],"versionCode":int(os.environ["CODE"]),"sha256":hashlib.sha256(p.read_bytes()).hexdigest(),"signerSha256":os.environ["SIGNER"].replace(":","").lower(),"url":"https://github.com/"+os.environ["GITHUB_REPOSITORY"]+"/releases/download/"+os.environ["TAG"]+"/"+p.name}))
