"""Extract a reviewed, checksummed upstream player AAR bundle from a zip."""
import argparse
from pathlib import Path
import re
import shutil
import zipfile

def install(bundle, dest):
    destination = Path(dest)
    destination.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(bundle) as z:
        entries = {}
        total = 0
        for info in z.infolist():
            if info.is_dir():
                continue
            name = Path(info.filename).name
            if not re.fullmatch(r"lib-[a-zA-Z0-9_.-]+\.aar", name):
                continue
            if name in entries:
                raise ValueError(f"Duplicate AAR: {name}")
            total += info.file_size
            if total > 1024 * 1024 * 1024:
                raise ValueError("AAR bundle exceeds 1 GB")
            entries[name] = info
        if not entries:
            raise ValueError("No lib-*.aar found in bundle")
        for name, info in entries.items():
            with z.open(info) as src, (destination / name).open("wb") as out:
                shutil.copyfileobj(src,out)
            if not zipfile.is_zipfile(destination / name):
                raise ValueError(f"Invalid AAR: {name}")
        print("Installed:", ", ".join(sorted(entries)))

if __name__ == "__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("bundle")
    parser.add_argument("destination")
    args=parser.parse_args()
    install(args.bundle,args.destination)
