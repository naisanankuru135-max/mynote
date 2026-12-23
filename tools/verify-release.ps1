param(
  [string]$Version = '7.6.0',
  [int]$Code = 50,
  [string]$BuildTools = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0"
)
$ErrorActionPreference = 'Stop'
$apk = Join-Path $PSScriptRoot '../app/build/outputs/apk/release/app-release.apk'
$package = & "$BuildTools\aapt.exe" dump badging $apk
if ($LASTEXITCODE -or !$package[0].StartsWith("package: name='com.mynote.app' versionCode='$Code' versionName='$Version' ")) { throw 'Unexpected package or version' }
$cert = & "$BuildTools\apksigner.bat" verify --print-certs $apk
if ($LASTEXITCODE -or $cert -notcontains 'Signer #1 certificate SHA-256 digest: de9a152b3d3935d02518d75f34324e1b33ba838e02391ea8736a882ac02b2335') { throw 'Does not match the installed signing identity' }
Get-FileHash -Algorithm SHA256 -LiteralPath $apk
