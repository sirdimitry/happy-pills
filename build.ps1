#requires -Version 7.0
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
function Invoke-Step([string]$Program,[string[]]$Arguments){
    & $Program @Arguments
    if($LASTEXITCODE -ne 0){throw "Build step failed: $Program ($LASTEXITCODE)"}
}
function Get-Dependency([string]$Url,[string]$Target,[string]$Expected){
    if(!(Test-Path -LiteralPath $Target)){
        Invoke-Step 'curl.exe' @('--fail','--silent','--show-error','--location','--retry','2','--output',"$Target.part",$Url)
        if((Get-FileHash -LiteralPath "$Target.part").Hash -ne $Expected){throw "Dependency checksum mismatch: $Url"}
        Move-Item -LiteralPath "$Target.part" -Destination $Target -Force
    }
    if((Get-FileHash -LiteralPath $Target).Hash -ne $Expected){throw "Dependency checksum mismatch: $Target"}
}
$sdk = $env:ANDROID_SDK_ROOT
if(!$sdk){$sdk=$env:ANDROID_HOME}
if(!$sdk -or !$env:JAVA_HOME){throw 'Set ANDROID_SDK_ROOT and JAVA_HOME first.'}
$bt=Join-Path $sdk 'build-tools\36.1.0'
$androidJar=Join-Path $sdk 'platforms\android-36\android.jar'
if(!(Test-Path -LiteralPath $androidJar)){throw 'Install Android SDK platform 36.'}
$deps=Join-Path $PSScriptRoot '.deps'; $models=Join-Path $deps 'models'; $build=Join-Path $PSScriptRoot 'build'
New-Item -ItemType Directory -Force $deps,$models,$build | Out-Null
$work=Join-Path $build ([Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force $work,"$work\gen","$work\classes","$work\dex" | Out-Null
$aar=Join-Path $deps 'Tesseract4Android-4.9.0.aar'
Get-Dependency 'https://jitpack.io/cz/adaptech/tesseract4android/tesseract4android/4.9.0/tesseract4android-4.9.0.aar' $aar 'bce5d6413a1a5ae3d7240033fbbc851ba3217d0a08d9769400e17a077f42cb2a'
$data='https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/87416418657359cb625c412a48b6e1d6d41c29bd'
Get-Dependency "$data/eng.traineddata" "$models\eng.traineddata" '7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2'
Get-Dependency "$data/rus.traineddata" "$models\rus.traineddata" 'e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225'
$zxing=Join-Path $deps 'zxing-3.5.4.jar'
Get-Dependency 'https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.4/core-3.5.4.jar' $zxing '71DE5D89341B5FCF5DD89DA7F44E84D825D0E084CDF3EC77C9ABE26B0F0CEB13'

$ort=Join-Path $deps 'onnxruntime-android-1.23.2.aar'
Get-Dependency 'https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.23.2/onnxruntime-android-1.23.2.aar' $ort '82048D1F462218ADAE4BA76477089AB0BA76093D84F733540066DB1A8BA6B827'
Get-Dependency 'https://huggingface.co/PaddlePaddle/PP-OCRv6_tiny_det_onnx/resolve/2ba1506/inference.onnx' "$models\pack-tiny-det.onnx" '193BAB7A04FCA699A6C82E6ABB5B81BDB28177F0ABD4062552B04908DAFB19F8'
Get-Dependency 'https://huggingface.co/PaddlePaddle/PP-OCRv6_tiny_rec_onnx/resolve/2612ab3/inference.onnx' "$models\pack-tiny-rec.onnx" '9EF676D6ED3C88256A2D92C640C44F25B0C40947E111B14B8BE8F594091563E6'
Get-Dependency 'https://www.modelscope.cn/models/RapidAI/RapidOCR/resolve/v3.10.0/onnx/PP-OCRv5/rec/eslav_PP-OCRv5_rec_mobile.onnx' "$models\pack-eslav-rec.onnx" '08705D6721849B1347D26187F15A5E362C431963A2A62BFFF4FEAC578C489AAB'
$java=Join-Path $env:JAVA_HOME 'bin'
$tessJar=Join-Path $work 'classes.jar'
$ortJar=Join-Path $work 'ort\classes.jar'
Invoke-Step 'python' @('-c','import sys,zipfile; zipfile.ZipFile(sys.argv[1]).extract("classes.jar",sys.argv[2])',$ort,"$work\ort")
Invoke-Step 'python' @('-c','import sys,zipfile; zipfile.ZipFile(sys.argv[1]).extract("classes.jar",sys.argv[2])',$aar,$work)
Invoke-Step "$bt\aapt2.exe" @('compile','--dir','res','-o',"$work\res.zip")
$catalog="$deps\mdlp-20261217.csv"
Get-Dependency 'https://xn--80aaani3am7aog.xn--80ajghhoc2aj1c8b.xn--p1ai/bi/api/opendata/7731376812-MDLPGtins/data/data-20261217-structure-20240611.csv' $catalog '03A41B8F090C1CA56DA2BCF10A29061DBCC0197FDB18048FB4A97850BFA09F16'
if((Get-FileHash -LiteralPath $catalog).Hash -ne '03A41B8F090C1CA56DA2BCF10A29061DBCC0197FDB18048FB4A97850BFA09F16'){throw 'Public catalog checksum mismatch'}
New-Item -ItemType Directory -Force "$work\assets" | Out-Null
Invoke-Step 'python' @('tools/build_catalog.py',$catalog,"$work\assets\med-catalog.tsv.gz")
Invoke-Step 'python' @('tools/build_retail_catalog.py','tools/retail-ean.tsv',"$work\assets\retail-ean.tsv.gz")
Invoke-Step "$bt\aapt2.exe" @('link','-I',$androidJar,'--manifest','AndroidManifest.xml','--java',"$work\gen",'-A',"$work\assets",'-o',"$work\base.apk","$work\res.zip")
$sources=@(Get-ChildItem 'src',"$work\gen" -Recurse -Filter *.java | ForEach-Object FullName)
Invoke-Step "$java\javac.exe" (@('--release','8','-encoding','UTF-8','-cp',"$androidJar;$tessJar;$zxing;$ortJar",'-d',"$work\classes")+$sources)
Invoke-Step "$java\jar.exe" @('cf',"$work\program.jar",'-C',"$work\classes",'.')
Invoke-Step "$bt\d8.bat" @('--lib',$androidJar,'--min-api','26','--output',"$work\dex","$work\program.jar",$tessJar,$zxing,$ortJar)
Invoke-Step 'python' @('tools/package_apk.py',"$work\base.apk","$work\dex",$aar,$models,"$work\unaligned.apk",$ort)
Invoke-Step "$bt\zipalign.exe" @('-P','16','-f','4',"$work\unaligned.apk","$work\aligned.apk")
Invoke-Step "$bt\zipalign.exe" @('-P','16','-c','4',"$work\aligned.apk")
Copy-Item -LiteralPath "$work\aligned.apk" -Destination "$build\HappyPills-unsigned.apk" -Force
Get-Item "$build\HappyPills-unsigned.apk"
