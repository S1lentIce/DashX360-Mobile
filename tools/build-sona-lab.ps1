param([Parameter(Mandatory=$true)][string]$SdkZip)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$SdkZip = (Resolve-Path $SdkZip).Path
Set-Location $root
function Check-Exit { if ($LASTEXITCODE -ne 0) { throw "Previous command failed ($LASTEXITCODE)." } }
if (!(Test-Path app/sona-sdk)) {
    python tools/install_sona_sdk.py $SdkZip
    Check-Exit
} else { Write-Host "Using existing local SDK; check that it is the reviewed 1.2.0 package." }
if (!(Test-Path app/libs/xendroid-core.aar) -or !(Test-Path app/libs/libdash_recomp_test.so) -or !(Test-Path app/libs/Xenia-LICENSE.txt)) {
    $core = Join-Path ([System.IO.Path]::GetTempPath()) ("dashx360-core-" + [guid]::NewGuid())
    try {
        gh run download 46801383010 -R S1lentIce/DashX360-Mobile -n xendroid-native-aar -D $core
        Check-Exit
        New-Item -ItemType Directory -Force app/libs | Out-Null
        Copy-Item "$core/xendroid-core.aar","$core/libdash_recomp_test.so","$core/Xenia-LICENSE.txt" app/libs/
    } finally { if(Test-Path $core){Remove-Item $core -Recurse -Force} }
}
New-Item -ItemType Directory -Force app/src/main/jniLibs/arm64-v8a,app/src/main/assets/licenses | Out-Null
Copy-Item app/libs/libdash_recomp_test.so app/src/main/jniLibs/arm64-v8a/ -Force
Copy-Item app/libs/Xenia-LICENSE.txt app/src/main/assets/licenses/ -Force
$up = Join-Path ([System.IO.Path]::GetTempPath()) ("dashx360-upstream-" + [guid]::NewGuid())
try {
    git init $up
    Check-Exit
    git -C $up fetch --depth=1 https://github.com/ZivvoZ/dashx360.git 7d92705cf2131e6159120cfa5ae10736ddfabf68
    Check-Exit
    git -C $up checkout --detach FETCH_HEAD
    Check-Exit
    python tools/import_upstream.py $up app/src/main/assets/upstream/metro.json
    Check-Exit
} finally { if(Test-Path $up){Remove-Item $up -Recurse -Force} }
gradle :app:assembleDebug -PdashSona=true --no-daemon --stacktrace
Check-Exit
Write-Host "Separate lab APK: app/build/outputs/apk/debug/app-debug.apk. Existing install remains unchanged."
