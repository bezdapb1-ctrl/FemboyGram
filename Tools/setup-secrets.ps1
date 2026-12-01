# Creates the signing key and stores all build secrets on GitHub. Nothing is printed.
$ErrorActionPreference = 'Stop'
$repo = 'bezdapb1-ctrl/FemboyGram'
$dir = Join-Path $env:USERPROFILE 'FemboyGram-signing'
$ks = Join-Path $dir 'release.keystore'
$pf = Join-Path $dir 'password.txt'
New-Item -ItemType Directory -Force $dir | Out-Null
if (-not (Test-Path $ks)) {
    $b = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
    $env:FG_PASS = ([BitConverter]::ToString($b) -replace '-', '').ToLower()
    [IO.File]::WriteAllText($pf, $env:FG_PASS)
    $kt = (Get-Command keytool -ErrorAction SilentlyContinue).Source
    if (-not $kt) { $kt = (Get-ChildItem 'C:\Program Files\*\*\bin\keytool.exe', 'C:\Program Files\*\bin\keytool.exe', 'C:\Program Files\*\*\jbr\bin\keytool.exe' -ErrorAction SilentlyContinue | Select-Object -First 1).FullName }
    if (-not $kt) { throw 'keytool not found (JDK is needed)' }
    & $kt -genkeypair -keystore $ks -storetype PKCS12 -alias femboygram -keyalg RSA -keysize 4096 -validity 20000 -dname 'CN=FemboyGram' '-storepass:env' FG_PASS '-keypass:env' FG_PASS
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
}
[IO.File]::ReadAllText($pf) | gh secret set KEYSTORE_PASS -R $repo
[Convert]::ToBase64String([IO.File]::ReadAllBytes($ks)) | gh secret set KEYSTORE_B64 -R $repo
Write-Host 'Enter API_ID and press Enter:'
gh secret set API_ID -R $repo
Write-Host 'Enter API_HASH and press Enter:'
gh secret set API_HASH -R $repo
$env:FG_PASS = $null
Write-Host "Done. Keep the folder $dir safe: without it updates cannot be installed over the old APK."
