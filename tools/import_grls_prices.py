
"""Build GRLS retail reference from the official current price registry workbook.
Usage: python tools/import_grls_prices.py ZIP tools/retail-ean.tsv
Refresh only: requires openpyxl. Android builds use the pinned, extracted TSV.
"""
import io
import re
import sys
import zipfile
from collections import defaultdict
from datetime import datetime
from pathlib import Path
import openpyxl

archive, output = sys.argv[1:]
def text(value):
    return " ".join(str(value or "").split())
def ean(value):
    code = text(value)
    if not re.fullmatch(r"[0-9]{13}", code) or not any(c != "0" for c in code):
        return ""
    return code if sum(int(c)*(1 if i%2==0 else 3) for i,c in enumerate(code[::-1])) % 10 == 0 else ""

form_strength = re.compile(
    r"(?i)^(таблетки|капсулы)([\w\s,()®\-–]*?),?\s+"
    r"([0-9]+(?:[.,][0-9]+)?\s*(?:мкг|мг|г|ме|ед))(?![а-яё])\s*,?\s*"
    r"(?=(?:[0-9]+\s*шт\.|[-–]))")
registration = re.compile(r"[\w№(). /–-]{3,48}")
with zipfile.ZipFile(archive) as z:
    books = [n for n in z.namelist() if re.fullmatch(r"lp\d{4}-\d{2}-\d{2}-1\.xlsx", n)]
    if len(books) != 1:
        raise ValueError("Unexpected GRLS archive")
    wb = openpyxl.load_workbook(io.BytesIO(z.read(books[0])), read_only=True, data_only=True)
    date = books[0][2:12]
    as_of = datetime.strptime(date, "%Y-%m-%d")
    values = wb["Действующие"].values
    if as_of.strftime("%d.%m.%Y") not in text(next(values)[0]):
        raise ValueError("Unexpected GRLS archive date")
    next(values)
    header = tuple(map(text, next(values)))
    if (header[0] != "МНН" or not header[1].startswith("Торговое наименование") or
        not header[2].startswith("Лекарственная форма, дозировка") or
        "в потреб. упаков-" not in header[5] or header[8] != "№ РУ" or
        header[10] != "Штрих-код (EAN13)" or header[11] != "Дата вступления в силу"):
        raise ValueError("Unexpected GRLS headers")
    records, blocked = defaultdict(set), set()
    for r in values:
        k = ean(r[10])
        if not k:
            continue
        if not isinstance(r[11], datetime):
            blocked.add(k)
            continue
        if r[11] > as_of:
            continue
        match = form_strength.match(text(r[2]))
        name, generic, reg = text(r[1]).replace("®","").strip(), text(r[0]), text(r[8])
        total = r[5]
        if (not match or not name or not generic or not registration.fullmatch(reg) or
                isinstance(total, bool) or not isinstance(total, int) or not 1 <= total <= 1000):
            blocked.add(k)
            continue
        form = " ".join((match[1]+match[2]).rstrip(" ,").casefold().split())
        dose = re.sub(r"\s+", " ", match[3].casefold()).replace(".", ",")
        unit = "таблеток" if match[1].casefold()=="таблетки" else "капсул"
        fields=(name, generic, dose, form, "", reg, f"{total} {unit}", "", "")
        records[k].add(fields)
    rows = {k:next(iter(v)) for k,v in records.items() if k not in blocked and len(v)==1}
    for k,n in (("8901148007017",20),("8901148228726",30)):
        assert rows[k][0]=="Цетрин" and rows[k][2]=="10 мг" and rows[k][6]==f"{n} таблеток", k
    if len(rows)<1000:
        raise ValueError(f"Unexpectedly small supplement: {len(rows)}")
    with Path(output).open("w",encoding="utf-8",newline="\n") as f:
        f.write("# GRLS active price registry snapshot "+date+"\n")
        for code,data in sorted(rows.items()):
            f.write("\t".join(("0"+code, *data))+"\n")
    print(f"GRLS {date}: {len(rows)} clean unambiguous EANs")
