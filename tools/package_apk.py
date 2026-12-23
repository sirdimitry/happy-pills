"""Package app resources, DEX, OCR language data and native OCR libraries."""
from pathlib import Path
import sys
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile

base, dex, aar, models, output, ort = map(Path, sys.argv[1:])
with ZipFile(base) as resources, ZipFile(aar) as dependency, ZipFile(output, "w") as apk:
    for info in resources.infolist():
        apk.writestr(info, resources.read(info))
    for file in sorted(dex.glob("classes*.dex")):
        apk.write(file, file.name, compress_type=ZIP_DEFLATED)
    for model in sorted(models.glob("*.traineddata")):
        apk.write(model, f"assets/{model.name}", compress_type=ZIP_DEFLATED)
    for name in ("pack-tiny-det.onnx", "pack-tiny-rec.onnx", "pack-eslav-rec.onnx"):
        apk.write(models / name, f"assets/{name}", compress_type=ZIP_DEFLATED)
    for name in ("pack-tiny-dict.txt", "pack-eslav-dict.txt", "pack-models-notice.txt", "pack-models-apache.txt", "onnxruntime-license.txt", "onnxruntime-notices.txt"):
        apk.write(Path("ocr-assets") / name, f"assets/{name}", compress_type=ZIP_DEFLATED)
    with ZipFile(ort) as runtime:
        supported = {p.split("/")[1] for p in dependency.namelist() if p.startswith("jni/") and p.endswith(".so")}
        for name in sorted(runtime.namelist()):
            if name.startswith("jni/") and name.endswith(".so") and name.split("/")[1] in supported:
                apk.writestr("lib/" + name[4:], runtime.read(name), compress_type=ZIP_STORED)
    for name in sorted(dependency.namelist()):
        if name.startswith("jni/") and name.endswith(".so"):
            apk.writestr("lib/" + name[4:], dependency.read(name), compress_type=ZIP_STORED)
