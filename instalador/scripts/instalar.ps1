# Deja Tiqueo funcionando después de copiar los programas (04_ARQUITECTURA §9.1 y §9.2). Lo ejecuta TiqueoSetup.exe
# como administrador, tanto en la primera instalación como al actualizar. Se puede repetir: conserva los datos,
# las contraseñas y los puertos que ya existan.
param(
    [string]$Programa = "$env:ProgramFiles\Tiqueo",
    [string]$Datos = "$env:ProgramData\Tiqueo"
)
. "$PSScriptRoot\comun.ps1"

$config = "$Datos\config"
$pgdata = "$Datos\pgdata"
$pgbin = "$Programa\pgsql\bin"

New-Item -ItemType Directory -Force $Datos | Out-Null
$registro = "$Datos\instalacion.log"

function Install-Tiqueo {
    foreach ($s in $ServicioAgente, $ServicioApp) { Stop-Servicio $s }

    # Carpetas. Se protegen antes de escribir contraseñas.
    foreach ($c in 'config', 'certificados', 'respaldos', 'logs', 'logs\servicios', 'agente') {
        New-Item -ItemType Directory -Force "$Datos\$c" | Out-Null
    }
    Set-Permisos $Datos @($CuentaLocal)
    New-Item -ItemType Directory -Force $pgdata | Out-Null

    # Configuración: solo la primera vez
    if (-not (Test-Path "$config\tiqueo.yml")) {
        if (Test-Path "$pgdata\PG_VERSION") {
            throw "Hay una base de datos en $pgdata, pero falta $config\tiqueo.yml con sus contraseñas."
        }
        Write-Paso 'Creando la configuración'
        $valores = @{
            PUERTO = Get-PuertoLibre 8080; PUERTO_BD = Get-PuertoLibre 5433
            CLAVE_APP = New-Clave; CLAVE_OWNER = New-Clave
            DATOS = $Datos; PROGRAMA = $Programa
        }
        [IO.File]::WriteAllText("$config\postgres.clave", (New-Clave))
        Copy-Plantilla "$Programa\config\agente.properties" "$config\agente.properties" $valores
        Copy-Plantilla "$Programa\config\tiqueo.yml" "$config\tiqueo.yml" $valores
    }
    $c = Read-Configuracion "$config\tiqueo.yml"

    Install-BaseDatos $c
    Install-Servicios
    Install-Accesos $c.Puerto

    Write-Paso 'Encendiendo Tiqueo'
    Start-Service $ServicioApp
    Wait-Tiqueo $c.Puerto
    # Después de Tiqueo, que es quien crea la clave del agente
    Start-Service $ServicioAgente
    Write-Paso "Listo: http://localhost:$($c.Puerto)"
}

function Install-BaseDatos($c) {
    if (-not (Test-Path "$pgdata\PG_VERSION")) {
        Write-Paso 'Creando la base de datos'
        # initdb renuncia a los permisos de administrador: necesita un permiso directo para quien instala
        $yo = '*' + [Security.Principal.WindowsIdentity]::GetCurrent().User.Value
        Set-Permisos $pgdata @($CuentaRed, $yo)
        $clave = "$pgdata.clave"
        Copy-Item "$config\postgres.clave" $clave
        Invoke-Programa icacls @($clave, '/grant', "${yo}:R", '/Q') | Out-Null
        try {
            Invoke-Programa "$pgbin\initdb.exe" @('-D', $pgdata, '-U', 'postgres', "--pwfile=$clave", '-A',
                'scram-sha-256', '-E', 'UTF8', '--locale=C', '--locale-provider=icu', '--icu-locale=es-CO')
        } finally {
            Remove-Item $clave
        }
        # Solo este equipo puede conectarse. Valores para 8 GB de RAM (RNF-07).
        Add-Content -Encoding ascii "$pgdata\postgresql.conf" @"

# Tiqueo
listen_addresses = '127.0.0.1'
port = $($c.PuertoBd)
max_connections = 30
shared_buffers = 128MB
logging_collector = on
log_directory = 'log'
log_filename = 'postgresql-%a.log'
log_truncate_on_rotation = on
log_rotation_age = 1d
# Sin DETAIL ni CONTEXT, que pueden traer datos de clientes (RNF-16)
log_error_verbosity = terse
"@
    }
    Set-Permisos $pgdata @($CuentaRed)

    if (-not (Test-Servicio $ServicioBd)) {
        Write-Paso 'Registrando el servicio de la base de datos'
        Invoke-Programa "$pgbin\pg_ctl.exe" @('register', '-N', $ServicioBd, '-D', $pgdata, '-S', 'auto',
            '-U', 'NT AUTHORITY\NetworkService')
        Set-Service $ServicioBd -DisplayName 'Tiqueo Base de datos'
    }
    Start-Service $ServicioBd

    $env:PGPASSWORD = [IO.File]::ReadAllText("$config\postgres.clave")
    $env:TIQUEO_CLAVE_OWNER = $c.ClaveOwner
    $env:TIQUEO_CLAVE_APP = $c.ClaveApp
    $env:PGCLIENTENCODING = 'UTF8'
    try {
        $conexion = @('-h', '127.0.0.1', '-p', $c.PuertoBd, '-U', 'postgres')
        for ($i = 1; $i -le 60; $i++) {
            & "$pgbin\pg_isready.exe" @conexion -q
            if ($LASTEXITCODE -eq 0) { break }
            Start-Sleep 1
        }
        if ($LASTEXITCODE -ne 0) { throw 'La base de datos no encendió en 60 segundos.' }
        Invoke-Programa "$pgbin\psql.exe" ($conexion + @('-d', 'postgres', '-X', '-q', '-f', "$PSScriptRoot\crear-base.sql"))
    } finally {
        Remove-Item Env:PGPASSWORD, Env:TIQUEO_CLAVE_OWNER, Env:TIQUEO_CLAVE_APP
    }
}

function Install-Servicios {
    foreach ($s in $ServicioApp, $ServicioAgente) {
        $exe = "$Programa\servicios\$s.exe"
        Copy-Plantilla "$Programa\config\$s.xml" "$Programa\servicios\$s.xml" @{ DATOS = $Datos; PROGRAMA = $Programa }
        if (-not (Test-Servicio $s)) {
            Write-Paso "Registrando el servicio $s"
            Invoke-Programa $exe @('install')
            # Cuenta con pocos permisos: si alguien atacara Tiqueo, no controlaría el equipo
            $r = Get-CimInstance Win32_Service -Filter "Name='$s'" |
                Invoke-CimMethod -MethodName Change -Arguments @{ StartName = 'NT AUTHORITY\LocalService'; StartPassword = '' }
            if ($r.ReturnValue -ne 0) { throw "No se pudo cambiar la cuenta del servicio $s ($($r.ReturnValue))" }
        }
    }
}

function Install-Accesos([int]$Puerto) {
    if (-not (Get-NetFirewallRule -DisplayName $ReglaFirewall -ErrorAction SilentlyContinue)) {
        # D-37: solo redes privadas y equipos de la misma red. El interruptor de Tiqueo sigue apagado.
        New-NetFirewallRule -DisplayName $ReglaFirewall -Direction Inbound -Action Allow -Protocol TCP `
            -LocalPort 8443 -Profile Private -RemoteAddress LocalSubnet | Out-Null
    }
    foreach ($carpeta in 'CommonDesktopDirectory', 'CommonPrograms') {
        $acceso = Join-Path ([Environment]::GetFolderPath($carpeta)) 'Tiqueo.url'
        Set-Content -Encoding ascii $acceso "[InternetShortcut]`r`nURL=http://localhost:$Puerto/`r`nIconFile=$Programa\tiqueo.ico`r`nIconIndex=0"
    }
}

function Wait-Tiqueo([int]$Puerto) {
    for ($i = 1; $i -le 90; $i++) {
        try {
            Invoke-WebRequest "http://127.0.0.1:$Puerto/" -UseBasicParsing -TimeoutSec 3 | Out-Null
            return
        } catch { Start-Sleep 1 }
    }
    throw "Tiqueo no respondió. Revise $Datos\logs\tiqueo.log"
}

try {
    Install-Tiqueo 2>&1 | Tee-Object -FilePath $registro -Append
} catch {
    Write-Paso "ERROR: $($_.Exception.Message)" | Tee-Object -FilePath $registro -Append
    exit 1
}
