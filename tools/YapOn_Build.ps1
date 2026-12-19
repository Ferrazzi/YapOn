# YapOn - update, build and install. Windows PowerShell 5.1 and PowerShell 7.
# Run from a clone of Ferrazzi/YapOn. Does not reset, stash, clean or uninstall.
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 2.0

function Find-Application([string]$Name) {
    $cmd = Get-Command $Name -CommandType Application -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($null -ne $cmd) { return $cmd.Source }
    return $null
}

function Step([string]$Label) {
    Write-Host ''
    Write-Host $Label -ForegroundColor Cyan
}


function Find-CompatibleJdk {
    $candidates = @($env:YAPON_JAVA_HOME, $env:JAVA_HOME)
    foreach ($base in @($env:ProgramFiles, $env:LOCALAPPDATA)) {
        if (-not $base) { continue }
        $candidates += (Join-Path $base 'Android\Android Studio\jbr')
        foreach ($vendor in @('Java','Zulu','Eclipse Adoptium','Microsoft','Amazon Corretto','BellSoft')) {
            $candidates += @(Get-ChildItem -LiteralPath (Join-Path $base $vendor) -Directory -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName })
        }
    }
    $javac = Find-Application 'javac.exe'
    if ($javac) { $candidates += (Split-Path (Split-Path $javac -Parent) -Parent) }
    foreach ($candidate in $candidates) {
        if ([string]::IsNullOrWhiteSpace($candidate)) { continue }
        if (-not (Test-Path -LiteralPath (Join-Path $candidate 'bin\java.exe') -PathType Leaf)) { continue }
        if (-not (Test-Path -LiteralPath (Join-Path $candidate 'bin\javac.exe') -PathType Leaf)) { continue }
        $release = Join-Path $candidate 'release'
        if (-not (Test-Path -LiteralPath $release -PathType Leaf)) { continue }
        $version = Get-Content -LiteralPath $release | Where-Object { $_ -match '^JAVA_VERSION=' } | Select-Object -First 1
        if ($version -match '^JAVA_VERSION="(17|18|19|20|21|22)([."+-])') {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }
    throw 'JDK compatibile non trovato. Installa JDK 17 o 21 oppure imposta YAPON_JAVA_HOME.'
}

function Find-ApkSigner([string]$Sdk) {
    $versions = @(Get-ChildItem -LiteralPath (Join-Path $Sdk 'build-tools') -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '^\d+\.\d+\.\d+$' } |
        Sort-Object { [version]$_.Name } -Descending)
    foreach ($version in $versions) {
        $signer = Join-Path $version.FullName 'apksigner.bat'
        if (Test-Path -LiteralPath $signer -PathType Leaf) { return $signer }
    }
    throw 'apksigner non trovato. Installa Android SDK Build-Tools.'
}

function Find-AndroidSdk([string]$Root) {
    $candidates = New-Object 'System.Collections.Generic.List[string]'
    $properties = Join-Path $Root 'local.properties'
    if (Test-Path -LiteralPath $properties -PathType Leaf) {
        foreach ($line in (Get-Content -LiteralPath $properties)) {
            if ($line -match '^\s*sdk\.dir\s*[=:]\s*(.+?)\s*$') {
                # Java properties typically encode C:\\... as C\:\\\\...
                $sdk = [regex]::Replace($Matches[1], '\\([\\: =#!])', '$1')
                $candidates.Add($sdk)
                break
            }
        }
    }
    foreach ($candidate in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)) {
        if (-not [string]::IsNullOrWhiteSpace($candidate)) { $candidates.Add($candidate) }
    }
    if ($env:LOCALAPPDATA) {
        $candidates.Add((Join-Path $env:LOCALAPPDATA 'Android\Sdk'))
    }
    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate -PathType Container) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }
    return $null
}

function Find-Adb([string]$Sdk) {
    if (-not [string]::IsNullOrWhiteSpace($Sdk)) {
        $candidate = Join-Path $Sdk 'platform-tools\adb.exe'
        if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
    }
    return (Find-Application 'adb.exe')
}

function Get-AdbDevices([string]$Adb) {
    $lines = @(& $Adb devices -l)
    if ($LASTEXITCODE -ne 0) { throw 'adb devices -l non riuscito.' }
    foreach ($line in $lines) {
        # Exclude the header and ADB daemon startup messages.
        if ($line -notmatch '^([^\s*]+)\s+(device|offline|unauthorized|authorizing|connecting|recovery|sideload|bootloader|rescue|no permissions|unknown)(?:\s+(.*))?$') {
            continue
        }
        $serial = $Matches[1]
        $state = $Matches[2]
        $detail = if ($Matches.ContainsKey(3)) { $Matches[3] } else { '' }
        $model = if ($detail -match '(?:^|\s)model:([^\s]+)') {
            $Matches[1].Replace('_', ' ')
        } else { $serial }
        $transport = if ($serial -match '^emulator-\d+$') {
            'Emulatore'
        } elseif ($serial -match ':\d+$|_adb-tls-(connect|pairing)\._tcp\.?$') {
            'Wi-Fi / rete'
        } else {
            'USB / ADB'
        }
        [PSCustomObject]@{ Serial = $serial; State = $state; Model = $model; Transport = $transport }
    }
}

function Read-WifiEndpoint([string]$Label) {
    $value = (Read-Host $Label).Trim()
    if ([string]::IsNullOrWhiteSpace($value)) { return $null }
    # IP/hostname:port, or bracketed IPv6:port. No arbitrary command options.
    if ($value -notmatch '^(?:[A-Za-z0-9][A-Za-z0-9.-]*|\[[0-9A-Fa-f:.%]+\]):([0-9]{1,5})$') {
        Write-Host 'Indirizzo non valido. Usa IP:porta (es. 192.168.1.25:37123).' -ForegroundColor Yellow
        return $null
    }
    $port = [int]$Matches[1]
    if ($port -lt 1 -or $port -gt 65535) {
        Write-Host 'Porta non valida.' -ForegroundColor Yellow
        return $null
    }
    return $value
}

function Select-AdbDevice([string]$Adb) {
    while ($true) {
        $all = @(Get-AdbDevices $Adb)
        $available = @($all | Where-Object { $_.State -eq 'device' })
        Write-Host ''
        Write-Host 'Dispositivi disponibili (debug USB o Wi-Fi)' -ForegroundColor Cyan
        if ($available.Count -eq 0) {
            Write-Host 'Nessun dispositivo autorizzato. Collega il cavo o attiva Debug wireless.' -ForegroundColor Yellow
        }
        for ($i = 0; $i -lt $available.Count; $i++) {
            $d = $available[$i]
            Write-Host ('  [{0}] {1} | {2} | {3}' -f ($i + 1), $d.Model, $d.Transport, $d.Serial)
        }
        foreach ($d in @($all | Where-Object { $_.State -ne 'device' })) {
            Write-Host ('  - {0} ({1}): {2}' -f $d.Model, $d.Serial, $d.State) -ForegroundColor Yellow
        }
        Write-Host ''
        Write-Host '  [R] Aggiorna elenco'
        Write-Host '  [C] Connetti via Wi-Fi a IP:porta di debug'
        Write-Host '  [P] Associa un dispositivo con il codice del Debug wireless'
        Write-Host '  [Q] Esci senza installare'
        $choice = (Read-Host 'Seleziona').Trim().ToUpperInvariant()
        if ($choice -eq 'Q') { return $null }
        if ($choice -eq 'R') { continue }
        if ($choice -eq 'C') {
            $endpoint = Read-WifiEndpoint 'Indirizzo e porta di debug (Invio per annullare)'
            if ($endpoint) {
                & $Adb connect $endpoint | Out-Host
                if ($LASTEXITCODE -ne 0) { Write-Host 'Connessione non riuscita.' -ForegroundColor Yellow }
            }
            continue
        }
        if ($choice -eq 'P') {
            Write-Host 'Sul telefono: Debug wireless > Associa dispositivo con codice di accoppiamento.'
            $endpoint = Read-WifiEndpoint 'Indirizzo e porta di associazione (Invio per annullare)'
            if ($endpoint) {
                # adb itself prompts for the temporary PIN; no PIN in arguments or logs.
                & $Adb pair $endpoint | Out-Host
                if ($LASTEXITCODE -eq 0) {
                    Write-Host 'Associazione completata. Se non appare in elenco usa C con la porta di DEBUG (diversa da quella di associazione).' -ForegroundColor Green
                } else {
                    Write-Host 'Associazione non riuscita. Controlla porta, codice e Platform Tools.' -ForegroundColor Yellow
                }
            }
            continue
        }
        $index = 0
        if ([int]::TryParse($choice, [ref]$index) -and $index -ge 1 -and $index -le $available.Count) {
            $selected = $available[$index - 1]
            $state = @(& $Adb -s $selected.Serial get-state)
            if ($LASTEXITCODE -eq 0 -and (($state -join '').Trim() -eq 'device')) { return $selected }
            Write-Host 'Il dispositivo non e piu disponibile. Aggiorno l''elenco.' -ForegroundColor Yellow
        } else {
            Write-Host 'Scelta non valida.' -ForegroundColor Yellow
        }
    }
}

$root = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
Push-Location -LiteralPath $root
try {
    Write-Host '============================================================' -ForegroundColor Cyan
    Write-Host '  YapOn - Talk freely. Stay private.'
    Write-Host '  AGGIORNA / COMPILA / INSTALLA'
    Write-Host '============================================================' -ForegroundColor Cyan
    Write-Host ('Progetto: ' + $root)

    $git = Find-Application 'git.exe'
    if (-not $git) { throw 'Git per Windows non trovato. Installa Git e riapri il terminale.' }
    $top = @(& $git rev-parse --show-toplevel)
    if ($LASTEXITCODE -ne 0 -or $top.Count -ne 1) {
        throw 'Esegui prima git clone https://github.com/Ferrazzi/YapOn.git in una cartella nuova. Non usare uno ZIP come clone.'
    }
    $repoRoot = (Resolve-Path -LiteralPath $top[0]).Path
    if ($repoRoot -ne $root) { throw 'Questa cartella non e la radice del clone YapOn.' }

    Step '[1/4] Aggiornamento da GitHub (solo fast-forward)'
    $origin = @(& $git remote get-url origin)
    if ($LASTEXITCODE -ne 0 -or $origin.Count -ne 1 -or $origin[0] -notmatch '^(?:https://github\.com/|git@github\.com:|ssh://git@github\.com/)Ferrazzi/YapOn(?:\.git)?/?$') {
        throw 'Il remote origin non corrisponde a Ferrazzi/YapOn. Controlla la configurazione Git.'
    }
    $branchLines = @(& $git branch --show-current)
    if ($LASTEXITCODE -ne 0 -or $branchLines.Count -ne 1 -or [string]::IsNullOrWhiteSpace($branchLines[0])) {
        throw 'Seleziona un branch locale (non un commit in detached HEAD).'
    }
    $branch = $branchLines[0].Trim()
    Write-Host ('Branch: ' + $branch)
    $dirty = @(& $git status --porcelain=v1 --untracked-files=normal)
    if ($LASTEXITCODE -ne 0) { throw 'Impossibile controllare lo stato Git.' }
    if ($dirty.Count -gt 0) {
        $dirty | Out-Host
        throw 'Ci sono modifiche locali. Salvale o gestiscile manualmente prima di aggiornare. Nessun file e stato sovrascritto.'
    }
    & $git fetch origin
    if ($LASTEXITCODE -ne 0) { throw 'Download da GitHub non riuscito. Controlla Internet e accesso al repository privato.' }
    $remoteRef = "refs/remotes/origin/$branch"
    & $git show-ref --verify --quiet $remoteRef
    if ($LASTEXITCODE -ne 0) { throw ('Il branch remoto origin/' + $branch + ' non esiste.') }
    & $git merge-base --is-ancestor HEAD $remoteRef
    if ($LASTEXITCODE -ne 0) {
        throw 'Il branch locale contiene commit non pubblicati o diverge dal remoto. Aggiornamento interrotto per proteggere il lavoro locale.'
    }
    # No merge commits, force checkout, reset, stash or clean.
    & $git merge --ff-only $remoteRef
    if ($LASTEXITCODE -ne 0) { throw 'Aggiornamento fast-forward non riuscito.' }
    $revision = @(& $git rev-parse --short HEAD)
    if ($LASTEXITCODE -ne 0) { throw 'Impossibile verificare il commit aggiornato.' }
    Write-Host ('Commit aggiornato: ' + ($revision -join '')) -ForegroundColor Green

    Step '[2/4] Ambiente Java e compilazione APK'
    $gradle = Join-Path $root 'gradlew.bat'
    if (-not (Test-Path -LiteralPath $gradle -PathType Leaf)) { throw 'Gradle wrapper mancante.' }
    $sdk = Find-AndroidSdk $root
    if (-not $sdk) {
        throw 'Android SDK non trovato. Configura local.properties (sdk.dir), ANDROID_HOME oppure ANDROID_SDK_ROOT.'
    }
    # Process-local variables only; never change persistent system configuration.
    $env:ANDROID_HOME = $sdk
    $env:ANDROID_SDK_ROOT = $sdk
    $adb = Find-Adb $sdk
    if (-not $adb) { throw 'ADB non trovato. Installa Android SDK Platform-Tools.' }
    Write-Host ('Android SDK: ' + $sdk)
    $jdk = Find-CompatibleJdk
    $env:JAVA_HOME = $jdk
    $env:Path = (Join-Path $jdk 'bin') + ';' + $env:Path
    Write-Host ('Java JDK: ' + $jdk)
    Write-Host '  [1] DEBUG - firma di sviluppo'
    Write-Host '  [2] RELEASE PROTETTA - R8 e certificato personale'
    do { $mode = (Read-Host 'Tipo APK [1/2]').Trim() } until ($mode -in @('1','2'))
    if ($mode -eq '2') {
        $keystore = 'D:\release_key.jks'
        if (-not (Test-Path -LiteralPath $keystore -PathType Leaf)) { throw ('Certificato non trovato: ' + $keystore) }
        $signer = Find-ApkSigner $sdk
        $alias = (Read-Host 'Alias chiave (Invio se contiene una sola chiave)').Trim()
        & $gradle '--no-daemon' "-Dorg.gradle.java.home=$jdk" ':app:assembleRelease'
        if ($LASTEXITCODE -ne 0) { throw 'Compilazione release fallita.' }
        $unsigned = Join-Path $root 'app\build\outputs\apk\release\app-release-unsigned.apk'
        $apk = Join-Path $root 'app\build\outputs\apk\release\app-release.apk'
        if (-not (Test-Path -LiteralPath $unsigned -PathType Leaf)) { throw 'APK release unsigned non trovato.' }
        if (Test-Path -LiteralPath $apk) { Remove-Item -LiteralPath $apk -Force }
        $signArgs = @('sign','--ks',$keystore,'--v2-signing-enabled','true','--v3-signing-enabled','true')
        if ($alias) { $signArgs += @('--ks-key-alias',$alias) }
        $signArgs += @('--out',$apk,$unsigned)
        Write-Host 'Inserisci la password quando richiesta da apksigner.'
        & $signer @signArgs
        if ($LASTEXITCODE -ne 0) { throw 'Firma release fallita. Nessun APK verra installato.' }
        & $signer verify --verbose --print-certs $apk
        if ($LASTEXITCODE -ne 0) { throw 'Verifica firma APK fallita.' }
        $hash = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash
        Write-Host ('SHA-256: ' + $hash)
        Set-Content -LiteralPath ($apk + '.sha256') -Value $hash -Encoding ASCII
    } else {
        & $gradle '--no-daemon' "-Dorg.gradle.java.home=$jdk" ':app:assembleDebug'
        if ($LASTEXITCODE -ne 0) { throw 'Compilazione debug fallita.' }
        $apk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
    }
    if (-not (Test-Path -LiteralPath $apk -PathType Leaf) -or (Get-Item -LiteralPath $apk).Length -le 0) {
        throw 'APK atteso non trovato o vuoto.'
    }
    Write-Host ('APK: ' + $apk) -ForegroundColor Green

    Step '[3/4] Selezione dispositivo ADB'
    & $adb start-server | Out-Host
    if ($LASTEXITCODE -ne 0) { throw 'Impossibile avviare ADB.' }
    $device = Select-AdbDevice $adb
    if ($null -eq $device) {
        Write-Host 'APK compilato. Installazione annullata dall''utente.' -ForegroundColor Yellow
        exit 0
    }

    Step '[4/4] Installazione APK'
    Write-Host ('Destinatario: ' + $device.Model + ' (' + $device.Serial + ')')
    # Explicit device only. Keep the existing app and its private data.
    & $adb -s $device.Serial install -r $apk
    if ($LASTEXITCODE -ne 0) {
        throw 'Installazione non riuscita. Verifica autorizzazione, spazio e firma dell''APK installato. Lo script non disinstalla YapOn.'
    }
    Write-Host ''
    Write-Host 'OPERAZIONE COMPLETATA: aggiornamento, compilazione e installazione riusciti.' -ForegroundColor Green
    exit 0
} catch {
    Write-Host ''
    Write-Host ('ERRORE: ' + $_.Exception.Message) -ForegroundColor Red
    exit 1
} finally {
    Pop-Location
}
 } |
        Sort-Object { [version]$_.Name } -Descending)
    foreach ($version in $versions) {
        $signer = Join-Path $version.FullName 'apksigner.bat'
        if (Test-Path -LiteralPath $signer -PathType Leaf) { return $signer }
    }
    throw 'apksigner non trovato. Installa Android SDK Build-Tools.'
}

function Find-AndroidSdk([string]$Root) {
    $candidates = New-Object 'System.Collections.Generic.List[string]'
    $properties = Join-Path $Root 'local.properties'
    if (Test-Path -LiteralPath $properties -PathType Leaf) {
        foreach ($line in (Get-Content -LiteralPath $properties)) {
            if ($line -match '^\s*sdk\.dir\s*[=:]\s*(.+?)\s*$') {
                # Java properties typically encode C:\\... as C\:\\\\...
                $sdk = [regex]::Replace($Matches[1], '\\([\\: =#!])', '$1')
                $candidates.Add($sdk)
                break
            }
        }
    }
    foreach ($candidate in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)) {
        if (-not [string]::IsNullOrWhiteSpace($candidate)) { $candidates.Add($candidate) }
    }
    if ($env:LOCALAPPDATA) {
        $candidates.Add((Join-Path $env:LOCALAPPDATA 'Android\Sdk'))
    }
    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate -PathType Container) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }
    return $null
}

function Find-Adb([string]$Sdk) {
    if (-not [string]::IsNullOrWhiteSpace($Sdk)) {
        $candidate = Join-Path $Sdk 'platform-tools\adb.exe'
        if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
    }
    return (Find-Application 'adb.exe')
}

function Get-AdbDevices([string]$Adb) {
    $lines = @(& $Adb devices -l)
    if ($LASTEXITCODE -ne 0) { throw 'adb devices -l non riuscito.' }
    foreach ($line in $lines) {
        # Exclude the header and ADB daemon startup messages.
        if ($line -notmatch '^([^\s*]+)\s+(device|offline|unauthorized|authorizing|connecting|recovery|sideload|bootloader|rescue|no permissions|unknown)(?:\s+(.*))?$') {
            continue
        }
        $serial = $Matches[1]
        $state = $Matches[2]
        $detail = if ($Matches.ContainsKey(3)) { $Matches[3] } else { '' }
        $model = if ($detail -match '(?:^|\s)model:([^\s]+)') {
            $Matches[1].Replace('_', ' ')
        } else { $serial }
        $transport = if ($serial -match '^emulator-\d+$') {
            'Emulatore'
        } elseif ($serial -match ':\d+$|_adb-tls-(connect|pairing)\._tcp\.?$') {
            'Wi-Fi / rete'
        } else {
            'USB / ADB'
        }
        [PSCustomObject]@{ Serial = $serial; State = $state; Model = $model; Transport = $transport }
    }
}

function Read-WifiEndpoint([string]$Label) {
    $value = (Read-Host $Label).Trim()
    if ([string]::IsNullOrWhiteSpace($value)) { return $null }
    # IP/hostname:port, or bracketed IPv6:port. No arbitrary command options.
    if ($value -notmatch '^(?:[A-Za-z0-9][A-Za-z0-9.-]*|\[[0-9A-Fa-f:.%]+\]):([0-9]{1,5})$') {
        Write-Host 'Indirizzo non valido. Usa IP:porta (es. 192.168.1.25:37123).' -ForegroundColor Yellow
        return $null
    }
    $port = [int]$Matches[1]
    if ($port -lt 1 -or $port -gt 65535) {
        Write-Host 'Porta non valida.' -ForegroundColor Yellow
        return $null
    }
    return $value
}

function Select-AdbDevice([string]$Adb) {
    while ($true) {
        $all = @(Get-AdbDevices $Adb)
        $available = @($all | Where-Object { $_.State -eq 'device' })
        Write-Host ''
        Write-Host 'Dispositivi disponibili (debug USB o Wi-Fi)' -ForegroundColor Cyan
        if ($available.Count -eq 0) {
            Write-Host 'Nessun dispositivo autorizzato. Collega il cavo o attiva Debug wireless.' -ForegroundColor Yellow
        }
        for ($i = 0; $i -lt $available.Count; $i++) {
            $d = $available[$i]
            Write-Host ('  [{0}] {1} | {2} | {3}' -f ($i + 1), $d.Model, $d.Transport, $d.Serial)
        }
        foreach ($d in @($all | Where-Object { $_.State -ne 'device' })) {
            Write-Host ('  - {0} ({1}): {2}' -f $d.Model, $d.Serial, $d.State) -ForegroundColor Yellow
        }
        Write-Host ''
        Write-Host '  [R] Aggiorna elenco'
        Write-Host '  [C] Connetti via Wi-Fi a IP:porta di debug'
        Write-Host '  [P] Associa un dispositivo con il codice del Debug wireless'
        Write-Host '  [Q] Esci senza installare'
        $choice = (Read-Host 'Seleziona').Trim().ToUpperInvariant()
        if ($choice -eq 'Q') { return $null }
        if ($choice -eq 'R') { continue }
        if ($choice -eq 'C') {
            $endpoint = Read-WifiEndpoint 'Indirizzo e porta di debug (Invio per annullare)'
            if ($endpoint) {
                & $Adb connect $endpoint | Out-Host
                if ($LASTEXITCODE -ne 0) { Write-Host 'Connessione non riuscita.' -ForegroundColor Yellow }
            }
            continue
        }
        if ($choice -eq 'P') {
            Write-Host 'Sul telefono: Debug wireless > Associa dispositivo con codice di accoppiamento.'
            $endpoint = Read-WifiEndpoint 'Indirizzo e porta di associazione (Invio per annullare)'
            if ($endpoint) {
                # adb itself prompts for the temporary PIN; no PIN in arguments or logs.
                & $Adb pair $endpoint | Out-Host
                if ($LASTEXITCODE -eq 0) {
                    Write-Host 'Associazione completata. Se non appare in elenco usa C con la porta di DEBUG (diversa da quella di associazione).' -ForegroundColor Green
                } else {
                    Write-Host 'Associazione non riuscita. Controlla porta, codice e Platform Tools.' -ForegroundColor Yellow
                }
            }
            continue
        }
        $index = 0
        if ([int]::TryParse($choice, [ref]$index) -and $index -ge 1 -and $index -le $available.Count) {
            $selected = $available[$index - 1]
            $state = @(& $Adb -s $selected.Serial get-state)
            if ($LASTEXITCODE -eq 0 -and (($state -join '').Trim() -eq 'device')) { return $selected }
            Write-Host 'Il dispositivo non e piu disponibile. Aggiorno l''elenco.' -ForegroundColor Yellow
        } else {
            Write-Host 'Scelta non valida.' -ForegroundColor Yellow
        }
    }
}

$root = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
Push-Location -LiteralPath $root
try {
    Write-Host '============================================================' -ForegroundColor Cyan
    Write-Host '  YapOn - Talk freely. Stay private.'
    Write-Host '  AGGIORNA / COMPILA / INSTALLA'
    Write-Host '============================================================' -ForegroundColor Cyan
    Write-Host ('Progetto: ' + $root)

    $git = Find-Application 'git.exe'
    if (-not $git) { throw 'Git per Windows non trovato. Installa Git e riapri il terminale.' }
    $top = @(& $git rev-parse --show-toplevel)
    if ($LASTEXITCODE -ne 0 -or $top.Count -ne 1) {
        throw 'Esegui prima git clone https://github.com/Ferrazzi/YapOn.git in una cartella nuova. Non usare uno ZIP come clone.'
    }
    $repoRoot = (Resolve-Path -LiteralPath $top[0]).Path
    if ($repoRoot -ne $root) { throw 'Questa cartella non e la radice del clone YapOn.' }

    Step '[1/4] Aggiornamento da GitHub (solo fast-forward)'
    $origin = @(& $git remote get-url origin)
    if ($LASTEXITCODE -ne 0 -or $origin.Count -ne 1 -or $origin[0] -notmatch '^(?:https://github\.com/|git@github\.com:|ssh://git@github\.com/)Ferrazzi/YapOn(?:\.git)?/?$') {
        throw 'Il remote origin non corrisponde a Ferrazzi/YapOn. Controlla la configurazione Git.'
    }
    $branchLines = @(& $git branch --show-current)
    if ($LASTEXITCODE -ne 0 -or $branchLines.Count -ne 1 -or [string]::IsNullOrWhiteSpace($branchLines[0])) {
        throw 'Seleziona un branch locale (non un commit in detached HEAD).'
    }
    $branch = $branchLines[0].Trim()
    Write-Host ('Branch: ' + $branch)
    $dirty = @(& $git status --porcelain=v1 --untracked-files=normal)
    if ($LASTEXITCODE -ne 0) { throw 'Impossibile controllare lo stato Git.' }
    if ($dirty.Count -gt 0) {
        $dirty | Out-Host
        throw 'Ci sono modifiche locali. Salvale o gestiscile manualmente prima di aggiornare. Nessun file e stato sovrascritto.'
    }
    & $git fetch origin
    if ($LASTEXITCODE -ne 0) { throw 'Download da GitHub non riuscito. Controlla Internet e accesso al repository privato.' }
    $remoteRef = "refs/remotes/origin/$branch"
    & $git show-ref --verify --quiet $remoteRef
    if ($LASTEXITCODE -ne 0) { throw ('Il branch remoto origin/' + $branch + ' non esiste.') }
    & $git merge-base --is-ancestor HEAD $remoteRef
    if ($LASTEXITCODE -ne 0) {
        throw 'Il branch locale contiene commit non pubblicati o diverge dal remoto. Aggiornamento interrotto per proteggere il lavoro locale.'
    }
    # No merge commits, force checkout, reset, stash or clean.
    & $git merge --ff-only $remoteRef
    if ($LASTEXITCODE -ne 0) { throw 'Aggiornamento fast-forward non riuscito.' }
    $revision = @(& $git rev-parse --short HEAD)
    if ($LASTEXITCODE -ne 0) { throw 'Impossibile verificare il commit aggiornato.' }
    Write-Host ('Commit aggiornato: ' + ($revision -join '')) -ForegroundColor Green

    Step '[2/4] Compilazione APK debug'
    $gradle = Join-Path $root 'gradlew.bat'
    if (-not (Test-Path -LiteralPath $gradle -PathType Leaf)) { throw 'Gradle wrapper mancante.' }
    $sdk = Find-AndroidSdk $root
    if (-not $sdk) {
        throw 'Android SDK non trovato. Configura local.properties (sdk.dir), ANDROID_HOME oppure ANDROID_SDK_ROOT.'
    }
    # Process-local variables only; never change persistent system configuration.
    $env:ANDROID_HOME = $sdk
    $env:ANDROID_SDK_ROOT = $sdk
    $adb = Find-Adb $sdk
    if (-not $adb) { throw 'ADB non trovato. Installa Android SDK Platform-Tools.' }
    Write-Host ('Android SDK: ' + $sdk)
    & $gradle ':app:assembleDebug'
    if ($LASTEXITCODE -ne 0) { throw 'Compilazione fallita. Nessun APK verra installato.' }
    $apk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
    if (-not (Test-Path -LiteralPath $apk -PathType Leaf) -or (Get-Item -LiteralPath $apk).Length -le 0) {
        throw 'APK debug atteso non trovato o vuoto.'
    }
    Write-Host ('APK: ' + $apk) -ForegroundColor Green

    Step '[3/4] Selezione dispositivo ADB'
    & $adb start-server | Out-Host
    if ($LASTEXITCODE -ne 0) { throw 'Impossibile avviare ADB.' }
    $device = Select-AdbDevice $adb
    if ($null -eq $device) {
        Write-Host 'APK compilato. Installazione annullata dall''utente.' -ForegroundColor Yellow
        exit 0
    }

    Step '[4/4] Installazione APK'
    Write-Host ('Destinatario: ' + $device.Model + ' (' + $device.Serial + ')')
    # Explicit device only. Keep the existing app and its private data.
    & $adb -s $device.Serial install -r $apk
    if ($LASTEXITCODE -ne 0) {
        throw 'Installazione non riuscita. Verifica autorizzazione, spazio e firma dell''APK installato. Lo script non disinstalla YapOn.'
    }
    Write-Host ''
    Write-Host 'OPERAZIONE COMPLETATA: aggiornamento, compilazione e installazione riusciti.' -ForegroundColor Green
    exit 0
} catch {
    Write-Host ''
    Write-Host ('ERRORE: ' + $_.Exception.Message) -ForegroundColor Red
    exit 1
} finally {
    Pop-Location
}
