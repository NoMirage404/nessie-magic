param([string[]]$Tasks = @(':core:test', ':app:assembleDebug', ':app:testDebugUnitTest', ':app:lintDebug', ':test-editor:assembleDebug'))
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Push-Location $projectRoot
try {
    $jdk = Get-ChildItem '.tools/jdk' -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName; $env:PATH = "$env:JAVA_HOME\bin;$env:PATH" }
    $env:GRADLE_USER_HOME = "$projectRoot/.tools/gradle-home"
    $env:ANDROID_USER_HOME = "$projectRoot/.tools/android-user"
    New-Item -ItemType Directory -Force $env:ANDROID_USER_HOME | Out-Null
    $env:IW_DEBUG_KEYSTORE = "$env:ANDROID_USER_HOME/debug.keystore"
    if (Test-Path -LiteralPath '.tools/robolectric-jars') { $env:IW_ROBOLECTRIC_JARS = "$projectRoot/.tools/robolectric-jars" }
    $gradle = Join-Path $projectRoot '.tools/gradle/gradle-8.11.1/bin/gradle.bat'
    if (Test-Path -LiteralPath $gradle) { & $gradle @Tasks --console=plain --no-daemon }
    else { & './gradlew.bat' @Tasks --console=plain --no-daemon }
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed: $LASTEXITCODE" }
} finally { Pop-Location }
