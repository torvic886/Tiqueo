# Arma en instalador\salida\programa lo que se copia en C:\Program Files\Tiqueo (04_ARQUITECTURA §9.1):
#   java\      Java reducido, solo con los módulos que Tiqueo usa: el equipo del negocio no necesita tener Java
#   app\       Tiqueo (backend)
#   agente\    agente de impresión
#   paginas\   pantallas de Angular ya compiladas
#   config\    plantillas de configuración; el instalador las completa
# No descarga nada por su cuenta. Uso, desde la carpeta del proyecto:  .\instalador\empaquetar.ps1
param([string]$Jdk = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot')
$ErrorActionPreference = 'Stop'

$raiz = Split-Path $PSScriptRoot
$programa = Join-Path $PSScriptRoot 'salida\programa'

function Invoke-Paso([string]$Nombre, [scriptblock]$Accion) {
    Write-Output "== $Nombre"
    $global:LASTEXITCODE = 0
    & $Accion
    if ($LASTEXITCODE -ne 0) { throw "Falló: $Nombre" }
}

Push-Location $raiz
try {
    $env:JAVA_HOME = $Jdk
    if (Test-Path $programa) { Remove-Item -Recurse -Force $programa }
    New-Item -ItemType Directory -Force "$programa\app", "$programa\agente", "$programa\config" | Out-Null

    Invoke-Paso 'Pantallas' { npm --prefix frontend run build --silent }
    # Las pruebas se corren aparte, antes de empaquetar.
    Invoke-Paso 'Tiqueo y agente' { .\mvnw.cmd -q -DskipTests package }

    $modulos = 'java.se,jdk.unsupported,jdk.charsets,jdk.crypto.ec,jdk.crypto.mscapi,jdk.localedata,jdk.management,jdk.naming.dns,jdk.net,jdk.zipfs'
    Invoke-Paso 'Java' {
        & "$Jdk\bin\jlink.exe" --add-modules $modulos --include-locales=es,en --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output "$programa\java"
    }

    Copy-Item backend\target\tiqueo.jar "$programa\app"
    Copy-Item agente\target\tiqueo-agente.jar "$programa\agente"
    Copy-Item -Recurse agente\target\libs "$programa\agente\libs"
    Copy-Item -Recurse frontend\dist\frontend\browser "$programa\paginas"
    Copy-Item "$PSScriptRoot\config\*" "$programa\config"
    Copy-Item frontend\public\favicon.ico "$programa\tiqueo.ico"

    Get-ChildItem $programa -Directory | ForEach-Object {
        $mb = (Get-ChildItem $_.FullName -Recurse -File | Measure-Object Length -Sum).Sum / 1MB
        '{0,-8} {1,6:N1} MB' -f $_.Name, $mb
    }
} finally {
    Pop-Location
}
