param(
  [string]$Device = "",
  [switch]$NoInstall
)

$ErrorActionPreference = "Stop"

$proj = $PSScriptRoot
$build = Join-Path $proj "build"
$gen = Join-Path $build "gen"
$obj = Join-Path $build "obj"
$dex = Join-Path $build "dex"
$resFlat = Join-Path $build "res_flat"

# Resolve Android SDK cleanly from standard environment variables or Windows default path
$sdkCandidates = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $env:LOCALAPPDATA "Android\Sdk")) | Where-Object { $_ -and (Test-Path $_) }
$sdk = $sdkCandidates | Select-Object -First 1
if (-not $sdk) { throw "Android SDK not found. Set ANDROID_HOME or ANDROID_SDK_ROOT." }

# Pick latest available build-tools (>= 34) and highest platform android.jar
$bt = Get-ChildItem (Join-Path $sdk "build-tools") -Directory | Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
$platformDir = Get-ChildItem (Join-Path $sdk "platforms") -Directory | Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
$androidJar = Join-Path $platformDir "android.jar"
$adb = Join-Path $sdk "platform-tools\adb.exe"
$keystore = Join-Path $proj "debug.keystore"

# Resolve Java toolchain (Android Studio JBR, JAVA_HOME, or PATH)
$jbrCandidates = @(
  "C:\Program Files\Android\Android Studio\jbr\bin",
  $(if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin" })
) | Where-Object { $_ -and (Test-Path (Join-Path $_ "javac.exe")) }
$jbr = $jbrCandidates | Select-Object -First 1
if ($jbr) {
  $env:PATH = "$jbr;$env:PATH"
  $javacCmd = Join-Path $jbr "javac.exe"
  $jarCmd = Join-Path $jbr "jar.exe"
  $keytoolCmd = Join-Path $jbr "keytool.exe"
} else {
  $javacCmd = "javac"
  $jarCmd = "jar"
  $keytoolCmd = "keytool"
}

if (Test-Path $build) { Remove-Item -Recurse -Force $build }
New-Item -ItemType Directory -Force -Path $gen, $obj, $dex, $resFlat | Out-Null

Write-Host "[1/6] Compiling resources with aapt2..."
$resZip = Join-Path $resFlat "resources.zip"
& "$bt\aapt2.exe" compile --dir (Join-Path $proj "res") -o $resZip
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[2/6] Linking resources & generating R.java..."
$unalignedApk = Join-Path $build "app-unaligned.apk"
& "$bt\aapt2.exe" link `
  -I $androidJar `
  --manifest (Join-Path $proj "AndroidManifest.xml") `
  --java $gen `
  -o $unalignedApk `
  $resZip
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[3/6] Compiling Java sources..."
$javaFiles = @(Get-ChildItem -Path (Join-Path $proj "src"), $gen -Recurse -Filter "*.java" | Select-Object -ExpandProperty FullName)
& $javacCmd --release 8 -encoding UTF-8 -classpath $androidJar -d $obj @javaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[4/6] Converting bytecode to DEX with d8..."
$classesJar = Join-Path $build "all_classes.jar"
if (Test-Path $classesJar) { Remove-Item $classesJar -Force }
& $jarCmd cf $classesJar -C $obj .
if ($LASTEXITCODE -ne 0) { throw "jar cf classes failed" }
& "$bt\d8.bat" --min-api 24 --lib $androidJar --output $dex $classesJar
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "[5/6] Packaging, zipaligning & signing APK..."
Push-Location $dex
& $jarCmd uf $unalignedApk "classes.dex"
Pop-Location
if ($LASTEXITCODE -ne 0) { throw "jar add classes.dex failed" }

$alignedApk = Join-Path $build "app-aligned.apk"
& "$bt\zipalign.exe" -f -p 4 $unalignedApk $alignedApk
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

if (-not (Test-Path $keystore)) {
  & $keytoolCmd -genkeypair -v -keystore $keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=CodexTV,O=Custom,C=TR" | Out-Null
  if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
}

$finalApk = Join-Path $build "CodexTV.apk"
& "$bt\apksigner.bat" sign --ks $keystore --ks-pass pass:android --key-pass pass:android --out $finalApk $alignedApk
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

$sizeKb = [Math]::Round((Get-Item $finalApk).Length / 1KB, 1)
Write-Host "Built: $finalApk ($sizeKb KB)"

if (-not $NoInstall) {
  if (-not $Device) {
    $detected = & $adb devices | Select-String "^\S+\s+device$" | Select-Object -First 1
    if ($detected) { $Device = ($detected.Line -split "\s+")[0] }
  }
  if (-not $Device) { throw "No connected ADB device found. Connect via ADB or pass -Device <ip:port>." }
  Write-Host "[6/6] Installing to Android TV ($Device)..."
  & $adb -s $Device install -r $finalApk
  if ($LASTEXITCODE -ne 0) { throw "adb install failed" }
  Write-Host "Install complete!"
}
