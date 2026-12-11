param(
    [ValidateSet("debug", "release")]
    [string]$Mode = "debug"
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$jdk = Get-ChildItem (Join-Path $root ".toolchain\jdk") -Directory -ErrorAction SilentlyContinue |
    Where-Object { Test-Path (Join-Path $_.FullName "bin\java.exe") } |
    Select-Object -First 1
$gradle = Get-ChildItem (Join-Path $root ".toolchain\gradle") -Directory -ErrorAction SilentlyContinue |
    Where-Object { Test-Path (Join-Path $_.FullName "bin\gradle.bat") } |
    Select-Object -First 1

if (-not $jdk) { throw "JDK not found under .toolchain\jdk" }
if (-not $gradle) { throw "Gradle not found under .toolchain\gradle" }

$sdk = Join-Path $root ".toolchain\android-sdk"
$env:JAVA_HOME = $jdk.FullName
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
$env:GRADLE_USER_HOME = Join-Path $root ".gradle"
$env:ANDROID_USER_HOME = Join-Path $root ".android"
$env:PATH = "$($jdk.FullName)\bin;$sdk\platform-tools;$env:PATH"

$task = if ($Mode -eq "release") { "assembleRelease" } else { "assembleDebug" }
& (Join-Path $gradle.FullName "bin\gradle.bat") -p $root $task
exit $LASTEXITCODE
