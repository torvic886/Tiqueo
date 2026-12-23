# Antes de reemplazar los programas: respaldo comprobado y servicios detenidos (04_ARQUITECTURA §9.2).
# Si el respaldo falla, termina con error y TiqueoSetup.exe no cambia nada.
param(
    [string]$Programa = "$env:ProgramFiles\Tiqueo",
    [string]$Datos = "$env:ProgramData\Tiqueo"
)
. "$PSScriptRoot\comun.ps1"
$registro = "$Datos\instalacion.log"

function Backup-Tiqueo {
    $c = Read-Configuracion "$Datos\config\tiqueo.yml"
    if ((Get-Service $ServicioBd).Status -ne 'Running') { Start-Service $ServicioBd; Start-Sleep 3 }

    # El mismo formato de nombre que usa Tiqueo: así aparece en Configuración → Respaldos
    $base = "$Datos\respaldos\tiqueo_{0:yyyyMMdd_HHmm}" -f (Get-Date)
    $archivo = "${base}_previo.dump"
    for ($i = 2; Test-Path $archivo; $i++) { $archivo = "${base}_${i}_previo.dump" }

    Write-Paso "Respaldando en $archivo"
    $env:PGPASSWORD = $c.ClaveOwner
    try {
        Invoke-Programa "$Programa\pgsql\bin\pg_dump.exe" @('-h', '127.0.0.1', '-p', $c.PuertoBd, '-U', 'tiqueo_owner',
            '-d', 'tiqueo', '-Fc', '-f', "$archivo.parcial")
        # Leerlo completo es la prueba de que sirve
        Invoke-Programa "$Programa\pgsql\bin\pg_restore.exe" @('-f', 'NUL', "$archivo.parcial")
        Move-Item "$archivo.parcial" $archivo
    } finally {
        Remove-Item Env:PGPASSWORD
        Remove-Item "$archivo.parcial" -ErrorAction SilentlyContinue
    }
    Write-Paso 'Respaldo hecho y comprobado'
}

try {
    & {
        # Tiqueo se detiene antes del respaldo: nada de lo entregado queda por fuera
        foreach ($s in $ServicioAgente, $ServicioApp) { Stop-Servicio $s }
        Backup-Tiqueo
        Stop-Servicio $ServicioBd
    } 2>&1 | Tee-Object -FilePath $registro -Append
} catch {
    Write-Paso "ERROR: $($_.Exception.Message)" | Tee-Object -FilePath $registro -Append
    # La versión que ya estaba sigue en su sitio: se vuelve a encender
    foreach ($s in $ServicioBd, $ServicioApp, $ServicioAgente) { Start-Service $s -ErrorAction SilentlyContinue }
    exit 1
}
