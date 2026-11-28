param([string] $BaseUrl = 'http://127.0.0.1:8081')

$ErrorActionPreference = 'Stop'
$base = $BaseUrl.TrimEnd('/')

function Ouvrir-Session([string] $Email, [string] $MotDePasse) {
    Invoke-RestMethod -Method Post -Uri "$base/api/auth/login" -ContentType 'application/json' `
        -Body (@{ email = $Email; password = $MotDePasse } | ConvertTo-Json -Compress)
}

function Lire-MotDePasse([string] $Message) {
    [System.Net.NetworkCredential]::new('', (Read-Host $Message -AsSecureString)).Password
}

$emailAdmin = Read-Host 'Adresse du compte administrateur de la base de charge'
$session = Ouvrir-Session $emailAdmin (Lire-MotDePasse 'Mot de passe administrateur')
$entetesAdmin = @{ Authorization = "Bearer $($session.token)" }
$agences = Invoke-RestMethod -Uri "$base/api/admin/branches" -Headers $entetesAdmin
$agence = $agences |
    Where-Object { $_.name -eq 'Agence de charge' } | Select-Object -First 1
if (-not $agence) { throw 'Lancez Dawri avec le profil charge et le compte de cette organisation.' }

$guichets = Invoke-RestMethod -Uri "$base/api/admin/branches/$($agence.id)/counters" -Headers $entetesAdmin
if ($guichets.Count -ne 20 -or ($guichets | Where-Object { -not $_.active -or $_.status -ne 'OPEN' })) {
    throw 'La base de charge doit contenir 20 guichets actifs et ouverts.'
}

$motDePasse = Lire-MotDePasse 'Mot de passe des comptes de charge (8 caracteres minimum, reutiliser en cas de relance)'
if ($motDePasse.Length -lt 8 -or [Text.Encoding]::UTF8.GetByteCount($motDePasse) -gt 72) {
    throw 'Saisissez entre 8 caracteres et 72 octets.'
}
$comptes = Invoke-RestMethod -Uri "$base/api/admin/users" -Headers $entetesAdmin

function Obtenir-Compte([string] $Email, [string] $Role) {
    $compte = $comptes | Where-Object { $_.email -eq $Email } | Select-Object -First 1
    if ($compte) {
        if ($compte.role -ne $Role -or -not $compte.active) { throw "Compte de charge incompatible ($Email)." }
        return $compte
    }
    Invoke-RestMethod -Method Post -Uri "$base/api/admin/users" -Headers $entetesAdmin -ContentType 'application/json' `
        -Body (@{ email = $Email; password = $motDePasse; role = $Role } | ConvertTo-Json -Compress)
}

$jetons = foreach ($guichet in $guichets) {
    $compte = Obtenir-Compte "k6-agent-$($guichet.number)@dawri.test" 'AGENT'
    $jeton = (Ouvrir-Session $compte.email $motDePasse).token
    if ($compte.counterId -ne $guichet.id) {
        Invoke-RestMethod -Method Put -Uri "$base/api/admin/users/$($compte.id)/counter" -Headers $entetesAdmin `
            -ContentType 'application/json' -Body (@{ counterId = $guichet.id } | ConvertTo-Json -Compress) | Out-Null
    }
    $jeton
}
$responsable = Obtenir-Compte 'k6-responsable@dawri.test' 'RESPONSABLE'
$jetonResponsable = (Ouvrir-Session $responsable.email $motDePasse).token
$env:BASE_URL = $base
$env:K6_AGENT_TOKENS = $jetons -join ','
$env:K6_RESPONSABLE_TOKEN = $jetonResponsable
Write-Host 'Comptes de charge prets. Lancez k6 run k6/load-test.js dans ce terminal.'
