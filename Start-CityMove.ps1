$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$jdk = [System.IO.Path]::GetFullPath((Join-Path $root '..\work\android-tools\jdk17\jdk-17.0.21.1+2'))
$sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$emulator = Join-Path $sdk 'emulator\emulator.exe'
$avd = 'CityMove_API35'

function Get-CityMoveDevice {
    foreach ($line in (& $adb devices)) {
        if ($line -match '^(emulator-\d+)\s+device$') {
            $id = $Matches[1]
            $name = (& $adb -s $id shell -n getprop ro.boot.qemu.avd_name 2>$null | Out-String).Trim()
            if ($name -eq $avd) { return $id }
        }
    }
    return $null
}

try {
    if (-not (Test-Path (Join-Path $jdk 'bin\java.exe'))) { throw 'JDK 17 not found.' }
    if (-not (Test-Path $adb) -or -not (Test-Path $emulator)) { throw 'Android SDK or Emulator not found.' }
    if (-not (Test-Path (Join-Path $env:USERPROFILE ".android\avd\$avd.ini"))) { throw "AVD '$avd' not found." }
    $env:JAVA_HOME = $jdk
    $env:Path = "$jdk\bin;$env:Path"

    Write-Host 'Building CityMove...'
    Push-Location (Join-Path $root 'android')
    try { & (Join-Path $root 'android\gradlew.bat') ':app:assembleDebug'; if ($LASTEXITCODE -ne 0) { throw 'Android build failed.' } }
    finally { Pop-Location }

    & $adb start-server | Out-Null
    $device = Get-CityMoveDevice
    if (-not $device) {
        $offline = @(& $adb devices | Select-String '^emulator-\d+\s+offline')
        if ($offline.Count -gt 0) {
            Write-Host 'Reconnecting the existing emulator...'
            & $adb reconnect offline | Out-Null
        } else {
            Write-Host "Starting $avd without loading a stale snapshot..."
            Start-Process -FilePath $emulator -ArgumentList @('-avd', $avd, '-no-snapshot-load') -WindowStyle Normal | Out-Null
        }
    }

    Write-Host 'Waiting for Android to finish booting...'
    for ($attempt = 0; $attempt -lt 180; $attempt++) {
        $device = Get-CityMoveDevice
        if ($device) {
            $booted = (& $adb -s $device shell -n getprop sys.boot_completed 2>$null | Out-String).Trim()
            if ($booted -eq '1') { break }
        } elseif ($attempt -gt 0 -and $attempt % 20 -eq 0) {
            & $adb reconnect offline | Out-Null
        }
        Start-Sleep -Seconds 2
    }
    if (-not $device -or $booted -ne '1') { throw 'Emulator did not finish booting. Check its window; existing data was not erased.' }

    $apk = Join-Path $root 'android\app\build\outputs\apk\debug\app-debug.apk'
    Write-Host 'Installing and opening CityMove...'
    & $adb -s $device install -r $apk
    if ($LASTEXITCODE -ne 0) { throw 'APK installation failed.' }
    & $adb -s $device shell -n am force-stop ua.citymove.app
    & $adb -s $device shell -n am start -n ua.citymove.app/.MainActivity
    if ($LASTEXITCODE -ne 0) { throw 'CityMove did not start.' }
    Write-Host 'CityMove is open.'
} catch {
    Write-Error $_
    exit 1
}
