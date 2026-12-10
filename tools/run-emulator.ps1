param([ValidateSet(28,33)][int]$Api = 33, [ValidateSet(5554,5556)][int]$Port = 5554)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$env:ANDROID_HOME = "$projectRoot/.tools/sdk"
$env:ANDROID_AVD_HOME = "$projectRoot/.tools/avd"
$env:ANDROID_USER_HOME = "$projectRoot/.tools/android-user"
$env:ANDROID_EMULATOR_HOME = $env:ANDROID_USER_HOME
$env:ANDROID_SDK_HOME = "$projectRoot/.tools/sdk-home"
New-Item -ItemType Directory -Force $env:ANDROID_USER_HOME,$env:ANDROID_SDK_HOME | Out-Null
$emulatorPath = Join-Path $projectRoot '.tools/sdk/emulator/emulator.exe'
$process = Start-Process -FilePath $emulatorPath -ArgumentList @('-avd',"inputweave-$Api",'-no-window','-no-audio','-no-snapshot','-no-boot-anim','-gpu','swiftshader_indirect','-memory','1536','-cores','2','-port',"$Port",'-no-metrics') -WindowStyle Hidden -PassThru -RedirectStandardOutput "$projectRoot/.tools/emulator-$Api-stdout.log" -RedirectStandardError "$projectRoot/.tools/emulator-$Api-stderr.log"
Write-Output "Emulator PID=$($process.Id)"
