$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$jdk = [System.IO.Path]::GetFullPath((Join-Path $root '..\work\android-tools\jdk17\jdk-17.0.21.1+2'))
$logRoot = Join-Path $env:LOCALAPPDATA 'CityMove\logs'
New-Item -ItemType Directory -Path $logRoot -Force | Out-Null

function Test-Port([int]$Port) {
    return [bool](Test-NetConnection '127.0.0.1' -Port $Port -InformationLevel Quiet -WarningAction SilentlyContinue)
}
function Wait-Port([int]$Port, [int]$Seconds) {
    for ($i = 0; $i -lt $Seconds; $i++) { if (Test-Port $Port) { return $true }; Start-Sleep -Seconds 1 }
    return $false
}
function Invoke-Docker([string[]]$Arguments) {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = @(& $docker.Source @Arguments 2>&1)
        $code = $LASTEXITCODE
    } catch {
        $output = @($_.Exception.Message)
        $code = 1
    } finally { $ErrorActionPreference = $previous }
    return [pscustomobject]@{ ExitCode = $code; Output = $output }
}
function Start-ServiceJar([string]$Name, [string]$Jar, [string]$Folder, [int]$Port) {
    if (Test-Port $Port) { Write-Host "$Name is already running."; return $true }
    $safeName = $Name.Replace(' ', '-')
    Start-Process -FilePath (Join-Path $jdk 'bin\java.exe') -ArgumentList @('-jar', $Jar) -WorkingDirectory $Folder `
        -RedirectStandardOutput (Join-Path $logRoot "$safeName.out.log") `
        -RedirectStandardError (Join-Path $logRoot "$safeName.err.log") -WindowStyle Hidden | Out-Null
    return (Wait-Port $Port 35)
}

try {
    if (-not (Test-Path (Join-Path $jdk 'bin\java.exe'))) { throw 'JDK 17 not found.' }
    $env:JAVA_HOME = $jdk
    $env:Path = "$jdk\bin;$env:Path"
    $secretRoot = Join-Path $env:LOCALAPPDATA 'CityMove\secrets'
    New-Item -ItemType Directory -Path $secretRoot -Force | Out-Null
    $keyStore = Join-Path $secretRoot 'citymove-dev.p12'
    $keyStorePassword = 'citymove-local-dev'
    $publicCert = Join-Path $root 'android\app\src\main\res\raw\citymove_dev.crt'
    $keytool = Join-Path $jdk 'bin\keytool.exe'
    if (-not (Test-Path $keyStore)) {
        & $keytool -genkeypair -alias citymove -keyalg RSA -keysize 2048 -validity 3650 -storetype PKCS12 `
            -keystore $keyStore -storepass $keyStorePassword -keypass $keyStorePassword `
            -dname 'CN=CityMove Local Development, O=CityMove, C=UA' `
            -ext 'SAN=dns:localhost,ip:127.0.0.1,ip:10.0.2.2' -noprompt
        if ($LASTEXITCODE -ne 0) { throw 'Could not create the local HTTPS certificate.' }
    }
    $env:CITYMOVE_TLS_KEYSTORE = $keyStore
    $env:CITYMOVE_TLS_PASSWORD = $keyStorePassword
    & $keytool -exportcert -rfc -alias citymove -keystore $keyStore -storepass $keyStorePassword -file $publicCert
    if ($LASTEXITCODE -ne 0) { throw 'Could not export the public HTTPS certificate.' }

    $docker = Get-Command docker -ErrorAction SilentlyContinue
    if (-not $docker) { throw 'Docker Desktop / docker compose is required for the backend.' }
    $dockerReady = $false
    for ($attempt = 0; $attempt -lt 9; $attempt++) {
        $check = Invoke-Docker @('info', '--format', '{{.ServerVersion}}')
        if ($check.ExitCode -eq 0) { $dockerReady = $true; break }
        $desktop = Join-Path $env:ProgramFiles 'Docker\Docker\Docker Desktop.exe'
        if ($attempt -eq 0 -and (Test-Path $desktop) -and -not (Get-Process 'Docker Desktop' -ErrorAction SilentlyContinue)) {
            Start-Process -FilePath $desktop -WindowStyle Hidden | Out-Null
        }
        Write-Host 'Waiting for Docker Desktop...'
        Start-Sleep -Seconds 10
    }
    if (-not $dockerReady) { throw 'Docker Desktop did not become ready.' }

    Write-Host 'Starting PostgreSQL...'
    Push-Location $root
    try {
        $compose = Invoke-Docker @('compose', 'up', '-d')
        $compose.Output | ForEach-Object { Write-Host $_ }
        if ($compose.ExitCode -ne 0) { throw 'PostgreSQL could not start.' }
    }
    finally { Pop-Location }
    $databaseReady = $false
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        & $docker.Source compose exec -T database pg_isready -U citymove -d citymove *> $null
        if ($LASTEXITCODE -eq 0) { $databaseReady = $true; break }
        Start-Sleep -Seconds 1
    }
    if (-not $databaseReady) { throw 'PostgreSQL did not become ready.' }

    $maven = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
    if (-not $maven) {
        $ideRoot = Join-Path $env:ProgramFiles 'JetBrains'
        if (Test-Path $ideRoot) {
            $maven = Get-ChildItem -LiteralPath $ideRoot -Directory -Filter 'IntelliJ IDEA*' |
                Sort-Object Name -Descending |
                ForEach-Object { Join-Path $_.FullName 'plugins\maven\lib\maven3\bin\mvn.cmd' } |
                Where-Object { Test-Path $_ } | Select-Object -First 1
        }
    }
    if (-not $maven) { throw 'Maven was not found. Install Maven or IntelliJ IDEA.' }

    if (-not (Test-Port 8081)) {
        Write-Host 'Building and starting the API server...'
        Push-Location (Join-Path $root 'server')
        try { & $maven -q -DskipTests package; if ($LASTEXITCODE -ne 0) { throw 'Server build failed.' } }
        finally { Pop-Location }
        if (-not (Start-ServiceJar 'CityMove server' (Join-Path $root 'server\target\server-1.0.0.jar') (Join-Path $root 'server') 8081)) { throw 'Server did not start. See %LOCALAPPDATA%\CityMove\logs.' }
    } else { Write-Host 'CityMove server is already running.' }

    if (-not (Test-Port 8443)) {
        Write-Host 'Building and starting the HTTPS gateway...'
        Push-Location (Join-Path $root 'gateway')
        try { & $maven -q -DskipTests package; if ($LASTEXITCODE -ne 0) { throw 'Gateway build failed.' } }
        finally { Pop-Location }
        if (-not (Start-ServiceJar 'CityMove gateway' (Join-Path $root 'gateway\target\gateway-1.0.0.jar') (Join-Path $root 'gateway') 8443)) { throw 'HTTPS gateway did not start. See %LOCALAPPDATA%\CityMove\logs.' }
    } else { Write-Host 'HTTPS gateway is already running.' }

    $curl = Get-Command curl.exe -ErrorAction SilentlyContinue
    if ($curl) {
        & $curl.Source --cacert $publicCert -sS -o NUL -w '%{http_code}' 'https://localhost:8443/' *> $null
        if ($LASTEXITCODE -ne 0) { throw 'HTTPS certificate check failed.' }
    }
    Write-Host 'PostgreSQL, API server and trusted HTTPS gateway are ready.'
    Write-Host 'Now run Start-CityMove.bat to open the emulator and app.'
} catch {
    Write-Error $_
    exit 1
}
