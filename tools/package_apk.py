"""Package app resources, DEX, OCR language data and native OCR libraries."""
from pathlib import Path
import sys
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile

base, dex, aar, models, output = map(Path, sys.argv[1:])
with ZipFile(base) as resources, ZipFile(aar) as dependency, ZipFile(output, "w") as apk:
    for info in resources.infolist():
        apk.writestr(info, resources.read(info))
    for file in sorted(dex.glob("classes*.dex")):
        apk.write(file, file.name, compress_type=ZIP_DEFLATED)
    for model in sorted(models.glob("*.traineddata")):
        apk.write(model, f"assets/{model.name}", compress_type=ZIP_DEFLATED)
    for name in sorted(dependency.namelist()):
        if name.startswith("jni/") and name.endswith(".so"):
            apk.writestr("lib/" + name[4:], dependency.read(name), compress_type=ZIP_STORED)
