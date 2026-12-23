# Quita los servicios, el firewall y los accesos directos. NO borra C:\ProgramData\Tiqueo: ahí están los datos y los
# respaldos, y al reinstalar Tiqueo los vuelve a usar.
param([string]$Programa = "$env:ProgramFiles\Tiqueo")
. "$PSScriptRoot\comun.ps1"

foreach ($s in $ServicioAgente, $ServicioApp, $ServicioBd) {
    if (Test-Servicio $s) {
        Stop-Servicio $s
        Invoke-Programa sc.exe @('delete', $s)
    }
}
Get-NetFirewallRule -DisplayName $ReglaFirewall -ErrorAction SilentlyContinue | Remove-NetFirewallRule
foreach ($carpeta in 'CommonDesktopDirectory', 'CommonPrograms') {
    Remove-Item (Join-Path ([Environment]::GetFolderPath($carpeta)) 'Tiqueo.url') -ErrorAction SilentlyContinue
}
