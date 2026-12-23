# Crea instalador\salida\TiqueoSetup.exe. No descarga nada: espera estos archivos en instalador\descargas y comprueba
# que sean los correctos:
#   WinSW.NET462.exe                              WinSW 2.15.0 (github.com/winsw/winsw)
#   postgresql-17.12-2-windows-x64-binaries.zip   PostgreSQL (get.enterprisedb.com)
# Además necesita Inno Setup 7.1.1. Uso, desde la carpeta del proyecto:  .\instalador\armar.ps1 -Version 0.1.0
param(
    [Parameter(Mandatory)][ValidatePattern('^\d+\.\d+\.\d+$')][string]$Version,
    [string]$Iscc = "$env:LOCALAPPDATA\Programs\Inno Setup 7\ISCC.exe"
)
. "$PSScriptRoot\scripts\comun.ps1"
$descargas = "$PSScriptRoot\descargas"
$programa = "$PSScriptRoot\salida\programa"
$winsw = "$descargas\WinSW.NET462.exe"
$postgres = "$descargas\postgresql-17.12-2-windows-x64-binaries.zip"

foreach ($archivo in $winsw, $postgres, $Iscc) {
    if (-not (Test-Path $archivo)) { throw "Falta $archivo" }
}
if ((Get-FileHash $winsw).Hash -ne 'EBE20E08107B2BB0B27125D22AEE432018B1A55F33FB2F4D9ACC678328D0515B') {
    throw 'WinSW.NET462.exe no es el archivo publicado por sus autores.'
}

& "$PSScriptRoot\empaquetar.ps1"

Write-Paso 'Servicios'
New-Item -ItemType Directory -Force "$programa\servicios" | Out-Null
foreach ($s in $ServicioApp, $ServicioAgente) {
    Copy-Item $winsw "$programa\servicios\$s.exe"
    Copy-Item "$PSScriptRoot\servicios\$s.xml" "$programa\config"
}

Write-Paso 'PostgreSQL, sin pgAdmin, documentación ni símbolos'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead($postgres)
try {
    foreach ($e in $zip.Entries) {
        if ($e.Name -and $e.FullName -match '^pgsql/(bin|lib|share)/' -and $e.FullName -notmatch '\.(pdb|lib)$|/doc/|\.\.') {
            $destino = Join-Path $programa $e.FullName
            New-Item -ItemType Directory -Force (Split-Path $destino) | Out-Null
            [IO.Compression.ZipFileExtensions]::ExtractToFile($e, $destino, $true)
        }
    }
} finally {
    $zip.Dispose()
}
# Un Windows limpio puede no tener estas bibliotecas de Microsoft; Java ya las trae.
foreach ($dll in 'vcruntime140.dll', 'vcruntime140_1.dll', 'msvcp140.dll') {
    if (-not (Test-Path "$programa\pgsql\bin\$dll")) { Copy-Item "$programa\java\bin\$dll" "$programa\pgsql\bin" }
}

Write-Paso 'Instalador'
Invoke-Programa $Iscc @('/Qp', "/DVersion=$Version", "$PSScriptRoot\tiqueo.iss")
$setup = Get-Item "$PSScriptRoot\salida\TiqueoSetup.exe"
Write-Paso ('{0} · {1:N0} MB' -f $setup.FullName, ($setup.Length / 1MB))
