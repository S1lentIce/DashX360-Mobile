# Run locally on Windows with Java keytool and GitHub CLI installed.
$ErrorActionPreference = "Stop"
$repo = "S1lentIce/DashX360-Mobile"
gh auth status
if ($LASTEXITCODE -ne 0) { throw "Run gh auth login first." }
$dir = Join-Path $HOME ".dashx360-signing"
New-Item -ItemType Directory -Path $dir -Force | Out-Null
$key = Join-Path $dir "dashx360-release.jks"
$alias = "dashx360"
if (!(Test-Path $key)) {
    keytool -genkeypair -keystore $key -alias $alias -keyalg RSA -keysize 2048 -validity 10000 -storetype PKCS12
    if ($LASTEXITCODE -ne 0) { throw "Key generation failed." }
}
$password = Read-Host "Enter the existing keystore password" -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($password)
try {
    $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    [Convert]::ToBase64String([IO.File]::ReadAllBytes($key)) | gh secret set DASHX360_KEYSTORE_BASE64 -R $repo
    if ($LASTEXITCODE -ne 0) { throw "Unable to save keystore secret." }
    $plain | gh secret set DASHX360_STORE_PASSWORD -R $repo
    if ($LASTEXITCODE -ne 0) { throw "Unable to save store password." }
    $plain | gh secret set DASHX360_KEY_PASSWORD -R $repo
    if ($LASTEXITCODE -ne 0) { throw "Unable to save key password." }
    $alias | gh secret set DASHX360_KEY_ALIAS -R $repo
    if ($LASTEXITCODE -ne 0) { throw "Unable to save alias." }
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    Remove-Variable plain -ErrorAction SilentlyContinue
}
Write-Host "Signing configured. Securely back up $key and its password."
Write-Host "Run the Build and release DashX360 Android workflow on main."
