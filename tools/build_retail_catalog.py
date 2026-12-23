"""Package the verified GRLS retail TSV as a deterministic offline asset."""
import gzip
import re
import sys
from pathlib import Path
src, dest = map(Path, sys.argv[1:])
records = {}
for row in src.read_text(encoding="utf-8-sig").splitlines():
    if row.startswith("#"):
        continue
    fields = row.split("\t")
    code = fields[0]
    if (len(fields) != 10 or code in records or
        not re.fullmatch(r"0[0-9]{13}", code) or code == "0"*14 or
        sum(int(c)*(1 if i%2==0 else 3) for i,c in enumerate(code[::-1]))%10):
        raise ValueError(f"Invalid or duplicate supplemental GTIN: {code}")
    records[code] = row
if len(records)<1000:
    raise ValueError("Unexpectedly small GRLS supplement")
dest.write_bytes(gzip.compress(("\n".join(records[k] for k in sorted(records))+"\n").encode("utf-8"), mtime=0))
print(f"Verified supplemental retail EANs: {len(records)}")
