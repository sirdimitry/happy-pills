"""Build the bundled offline public GTIN catalog. No local medicine data is used."""
import csv
import gzip
import io
import re
import sys
from collections import defaultdict

src, dst = sys.argv[1:]
def clean(value):
    return " ".join((value or "").split())[:440]

def valid(gtin):
    return (re.fullmatch(r"[0-9]{14}", gtin) and gtin != "0"*14
            and sum(int(d)*(3 if i%2 else 1) for i,d in enumerate(gtin[::-1])) % 10 == 0)

keys = ("prod_sell_name", "prod_name", "prod_d_name", "prod_form_name",
        "glf_name", "reg_id", "prod_desc", "prod_pack_1_2", "prod_pack_1_size", "prod_pack_1_name")
records = defaultdict(set)
with open(src, encoding="utf-8-sig", newline="") as f:
    reader = csv.DictReader(f, strict=True)
    if not set(keys + ("gtin","reg_status")) <= set(reader.fieldnames or ()):
        raise ValueError("Unexpected official catalog columns")
    for row in reader:
        key = clean(row["gtin"])
        if not valid(key) or clean(row["reg_status"]) != "Действующий":
            continue
        data = tuple(clean(row[x]) for x in keys)
        if data[5] and (data[0] or data[6]):
            records[key].add(data)
written = 0
with open(dst, "wb") as fd:
    with gzip.GzipFile(filename="", fileobj=fd, mode="wb", mtime=0) as zipped:
        with io.TextIOWrapper(zipped, encoding="utf-8", newline="\n") as out:
            for gtin, choices in sorted(records.items()):
                # Ambiguous strengths, forms or registration numbers must not be resolved by guessing.
                if len({(x[0],x[1],x[2],x[3],x[5],x[7],x[8],x[9]) for x in choices}) != 1:
                    continue
                out.write("\t".join((gtin,) + max(choices, key=lambda x:(sum(bool(v) for v in x),x)))+"\n")
                written += 1
if written < 50000:
    raise ValueError(f"Unexpectedly small catalog: {written}")
print(f"Official catalog: {written} indexed GTINs")
