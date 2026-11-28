param([switch] $ResetAdminPassword)

$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot

function Read-Password([string] $Prompt) {
    $secure = Read-Host $Prompt -AsSecureString
    return [System.Net.NetworkCredential]::new('', $secure).Password
}

# Utiliser le JDK du terminal ou celui installé pour IntelliJ.
$java = Get-Command java.exe -ErrorAction SilentlyContinue
if (-not $java) {
    $jdk = Get-ChildItem -LiteralPath (Join-Path $env:USERPROFILE '.jdks') -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\javac.exe') } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
    if ($jdk) {
        $env:JAVA_HOME = $jdk.FullName
        $env:Path = "$env:JAVA_HOME\bin;$env:Path"
        $java = Get-Command java.exe
    }
}
if (-not $java) {
    throw 'Java est introuvable. Installez un JDK 21 ou configurez JAVA_HOME.'
}

if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) {
    $env:DB_PASSWORD = Read-Password 'Mot de passe root de MySQL (choisi dans MySQL Configurator)'
}
if ([string]::IsNullOrEmpty($env:DB_PASSWORD)) {
    throw 'Le mot de passe MySQL est vide. Relancez le script et saisissez le mot de passe root.'
}

if ([string]::IsNullOrWhiteSpace($env:DAWRI_JWT_SECRET)) {
    $key = New-Object byte[] 32
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $random.GetBytes($key)
        $env:DAWRI_JWT_SECRET = [Convert]::ToBase64String($key)
    } finally {
        $random.Dispose()
    }
}

if ([string]::IsNullOrWhiteSpace($env:DAWRI_ADMIN_EMAIL)) {
    $env:DAWRI_ADMIN_EMAIL = 'admin@dawri.test'
}
if ($ResetAdminPassword) {
    $env:DAWRI_ADMIN_PASSWORD = ''
}
while ([string]::IsNullOrWhiteSpace($env:DAWRI_ADMIN_PASSWORD) -or
        $env:DAWRI_ADMIN_PASSWORD.Length -lt 8 -or
        [System.Text.Encoding]::UTF8.GetByteCount($env:DAWRI_ADMIN_PASSWORD) -gt 72) {
    $env:DAWRI_ADMIN_PASSWORD = Read-Password "Mot de passe Dawri pour $env:DAWRI_ADMIN_EMAIL (8 caracteres minimum, 72 octets maximum)"
    if ([string]::IsNullOrWhiteSpace($env:DAWRI_ADMIN_PASSWORD) -or
            $env:DAWRI_ADMIN_PASSWORD.Length -lt 8 -or
            [System.Text.Encoding]::UTF8.GetByteCount($env:DAWRI_ADMIN_PASSWORD) -gt 72) {
        Write-Host 'Mot de passe invalide. Saisissez au moins 8 caracteres et au maximum 72 octets.'
    }
}

Write-Host 'Construction de Dawri...'
& (Join-Path $PSScriptRoot 'mvnw.cmd') -DskipTests package
if ($LASTEXITCODE -ne 0) {
    throw 'La construction a echoue. Consultez les erreurs Maven ci-dessus.'
}

$log = Join-Path $PSScriptRoot 'target\dawri-startup.log'
Write-Host "Ouverture apres le message Started DawriApplication : http://127.0.0.1:8081/login.html"
Write-Host "Journal : $log"

# PowerShell 5 traite parfois la sortie stderr native comme une erreur bloquante.
$ErrorActionPreference = 'Continue'
$resetPassword = $ResetAdminPassword.IsPresent.ToString().ToLowerInvariant()
& $java.Source -jar (Join-Path $PSScriptRoot 'target\dawri-0.0.1-SNAPSHOT.jar') `
    --server.address=127.0.0.1 --server.port=8081 "--dawri.admin.reset-password=$resetPassword" 2>&1 |
    Tee-Object -FilePath $log
$code = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($code -ne 0) {
    throw "Dawri a quitte avec le code $code. Journal disponible dans $log"
}
