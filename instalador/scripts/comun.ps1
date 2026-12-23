# Funciones que comparten los scripts del instalador. Windows PowerShell 5.1, el que trae Windows.
$ErrorActionPreference = 'Stop'

$ServicioBd = 'TiqueoBD'
$ServicioApp = 'Tiqueo'
$ServicioAgente = 'TiqueoAgente'
$ReglaFirewall = 'Tiqueo (red local)'   # El mismo nombre que busca Configuración → Acceso

# Cuentas por su identificador: el nombre cambia con el idioma de Windows
$CuentaSistema = '*S-1-5-18'
$CuentaLocal = '*S-1-5-19'       # LocalService: Tiqueo y el agente, con pocos permisos
$CuentaRed = '*S-1-5-20'         # NetworkService: PostgreSQL
$CuentaAdministradores = '*S-1-5-32-544'

function Write-Paso([string]$Texto) {
    Write-Output ('{0:yyyy-MM-dd HH:mm:ss} {1}' -f (Get-Date), $Texto)
}

# Ejecuta un programa y se detiene si falla. PowerShell no lo hace por su cuenta.
function Invoke-Programa([string]$Programa, [string[]]$Argumentos) {
    $anterior = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'   # En 5.1, un aviso en stderr no es un error
    try {
        & $Programa @Argumentos 2>&1 | ForEach-Object { "$_" }
    } finally {
        $ErrorActionPreference = $anterior
    }
    if ($LASTEXITCODE -ne 0) { throw "$(Split-Path $Programa -Leaf) terminó con el código $LASTEXITCODE" }
}

function New-Clave {
    $bytes = New-Object byte[] 24
    $azar = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $azar.GetBytes($bytes) } finally { $azar.Dispose() }
    ($bytes | ForEach-Object { $_.ToString('x2') }) -join ''
}

# Mira los puertos en uso en cualquier dirección: Windows dejaría abrir 127.0.0.1 aunque otro programa use 0.0.0.0.
function Test-PuertoLibre([int]$Puerto) {
    $enUso = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
    -not ($enUso | Where-Object Port -eq $Puerto)
}

function Get-PuertoLibre([int]$Preferido) {
    foreach ($puerto in $Preferido..($Preferido + 20)) {
        if (Test-PuertoLibre $puerto) { return $puerto }
    }
    throw "No hay un puerto libre entre $Preferido y $($Preferido + 20)."
}

# Copia una plantilla y reemplaza los @@VALORES@@. Escribe UTF-8 sin BOM, que es lo que leen Java y WinSW.
function Copy-Plantilla([string]$Origen, [string]$Destino, [hashtable]$Valores) {
    $texto = [IO.File]::ReadAllText($Origen)
    foreach ($nombre in $Valores.Keys) {
        $texto = $texto.Replace("@@$nombre@@", ([string]$Valores[$nombre]).Replace('\', '/'))
    }
    if ($texto -match '@@[A-Z_]+@@') { throw "Falta el valor $($Matches[0]) en $Origen" }
    [IO.File]::WriteAllText($Destino, $texto, (New-Object Text.UTF8Encoding $false))
}

# Lee de tiqueo.yml lo que necesitan los scripts. El archivo lo escribe el instalador, así que su forma es conocida.
function Read-Configuracion([string]$Archivo) {
    $texto = [IO.File]::ReadAllText($Archivo)
    $leer = {
        param($patron, $que)
        if ($texto -notmatch $patron) { throw "No se encontró $que en $Archivo" }
        $Matches[1]
    }
    @{
        PuertoBd   = [int](& $leer 'jdbc:postgresql://127\.0\.0\.1:(\d+)/tiqueo' 'el puerto de la base de datos')
        Puerto     = [int](& $leer '(?m)^server:\s*\r?\n\s+port:\s*(\d+)' 'el puerto de Tiqueo')
        ClaveApp   = & $leer '(?ms)datasource:.*?password:\s*"([^"]+)"' 'la contraseña de la aplicación'
        ClaveOwner = & $leer '(?ms)flyway:.*?password:\s*"([^"]+)"' 'la contraseña del dueño'
    }
}

function Test-Servicio([string]$Nombre) {
    [bool](Get-Service $Nombre -ErrorAction SilentlyContinue)
}

function Stop-Servicio([string]$Nombre) {
    if ((Test-Servicio $Nombre) -and (Get-Service $Nombre).Status -ne 'Stopped') {
        Write-Paso "Deteniendo $Nombre"
        Stop-Service $Nombre -Force
        (Get-Service $Nombre).WaitForStatus('Stopped', [TimeSpan]::FromSeconds(60))
    }
}

# Deja una carpeta solo para los administradores, el sistema y las cuentas indicadas.
function Set-Permisos([string]$Carpeta, [string[]]$Cuentas) {
    $permisos = @("${CuentaAdministradores}:(OI)(CI)F", "${CuentaSistema}:(OI)(CI)F") +
        ($Cuentas | ForEach-Object { "${_}:(OI)(CI)M" })
    Invoke-Programa icacls (@($Carpeta, '/inheritance:r', '/grant:r') + $permisos + '/Q') | Out-Null
}
