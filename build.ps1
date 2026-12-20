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
$java=Join-Path $env:JAVA_HOME 'bin'
$tessJar=Join-Path $work 'classes.jar'
Invoke-Step 'python' @('-c','import sys,zipfile; zipfile.ZipFile(sys.argv[1]).extract("classes.jar",sys.argv[2])',$aar,$work)
Invoke-Step "$bt\aapt2.exe" @('compile','--dir','res','-o',"$work\res.zip")
Invoke-Step "$bt\aapt2.exe" @('link','-I',$androidJar,'--manifest','AndroidManifest.xml','--java',"$work\gen",'-o',"$work\base.apk","$work\res.zip")
$sources=@(Get-ChildItem 'src',"$work\gen" -Recurse -Filter *.java | ForEach-Object FullName)
Invoke-Step "$java\javac.exe" (@('--release','8','-encoding','UTF-8','-cp',"$androidJar;$tessJar",'-d',"$work\classes")+$sources)
Invoke-Step "$java\jar.exe" @('cf',"$work\program.jar",'-C',"$work\classes",'.')
Invoke-Step "$bt\d8.bat" @('--lib',$androidJar,'--min-api','26','--output',"$work\dex","$work\program.jar",$tessJar)
Invoke-Step 'python' @('tools/package_apk.py',"$work\base.apk","$work\dex",$aar,$models,"$work\unaligned.apk")
Invoke-Step "$bt\zipalign.exe" @('-P','16','-f','4',"$work\unaligned.apk","$work\aligned.apk")
Invoke-Step "$bt\zipalign.exe" @('-P','16','-c','4',"$work\aligned.apk")
Copy-Item -LiteralPath "$work\aligned.apk" -Destination "$build\HappyPills-unsigned.apk" -Force
Get-Item "$build\HappyPills-unsigned.apk"
