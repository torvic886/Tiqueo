; TiqueoSetup.exe (Inno Setup 7). Lo compila armar.ps1, que pasa la versión:  ISCC /DVersion=0.1.0 tiqueo.iss
; Instala y también actualiza: si Tiqueo ya está, hace un respaldo antes de cambiar nada.
#ifndef Version
  #define Version "0.0.0"
#endif

[Setup]
AppId={{B0C6D6A4-5F0B-4B8E-9C53-7A0E2D9F41C7}
AppName=Tiqueo
AppVersion={#Version}
AppPublisher=Tiqueo
DefaultDirName={commonpf64}\Tiqueo
DisableDirPage=yes
DisableProgramGroupPage=yes
PrivilegesRequired=admin
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.17763
OutputDir=salida
OutputBaseFilename=TiqueoSetup
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
; Los servicios los detiene antes-de-actualizar.ps1, después del respaldo
CloseApplications=no
UninstallDisplayName=Tiqueo

[Languages]
Name: "es"; MessagesFile: "compiler:Languages\Spanish.isl"

[InstallDelete]
; Restos de la versión anterior. Nunca se toca C:\ProgramData\Tiqueo.
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\agente"
Type: filesandordirs; Name: "{app}\paginas"
Type: filesandordirs; Name: "{app}\java"

[Files]
Source: "salida\programa\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion
Source: "scripts\*"; DestDir: "{app}\scripts"; Flags: ignoreversion
Source: "scripts\comun.ps1"; Flags: dontcopy
Source: "scripts\antes-de-actualizar.ps1"; Flags: dontcopy

[UninstallDelete]
Type: files; Name: "{app}\servicios\*.xml"
Type: files; Name: "{app}\servicios\*.log"

[UninstallRun]
Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\scripts\desinstalar.ps1"" -Programa ""{app}"""; Flags: runhidden waituntilterminated; RunOnceId: "Servicios"

[Code]
function EjecutarScript(const Archivo: String): Boolean;
var
  Codigo: Integer;
begin
  Result := Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'),
    '-NoProfile -ExecutionPolicy Bypass -File "' + Archivo + '" -Programa "' + ExpandConstant('{app}') + '"',
    '', SW_HIDE, ewWaitUntilTerminated, Codigo) and (Codigo = 0);
end;

{ Actualización: primero el respaldo. Si falla, no se cambia nada. }
function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  Result := '';
  if RegKeyExists(HKLM, 'SYSTEM\CurrentControlSet\Services\TiqueoBD') then
  begin
    WizardForm.PreparingLabel.Caption := 'Haciendo un respaldo de sus datos...';
    ExtractTemporaryFile('comun.ps1');
    ExtractTemporaryFile('antes-de-actualizar.ps1');
    if not EjecutarScript(ExpandConstant('{tmp}\antes-de-actualizar.ps1')) then
      Result := 'No se pudo hacer el respaldo previo, así que no se cambió nada. La causa está en '
        + ExpandConstant('{commonappdata}\Tiqueo\instalacion.log');
  end;
end;

procedure CurStepChanged(CurStep: TSetupStep);
begin
  if CurStep = ssPostInstall then
  begin
    WizardForm.StatusLabel.Caption := 'Preparando la base de datos y encendiendo Tiqueo. Puede tardar un par de minutos...';
    if not EjecutarScript(ExpandConstant('{app}\scripts\instalar.ps1')) then
      SuppressibleMsgBox('Los programas se copiaron, pero Tiqueo no quedó funcionando. Sus datos no se borraron.' + #13#10#13#10
        + 'La causa está en ' + ExpandConstant('{commonappdata}\Tiqueo\instalacion.log'), mbCriticalError, MB_OK, IDOK);
  end;
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
begin
  if CurUninstallStep = usPostUninstall then
    SuppressibleMsgBox('Tiqueo se desinstaló. Sus datos y respaldos siguen en ' + ExpandConstant('{commonappdata}\Tiqueo')
      + '. Si vuelve a instalar Tiqueo en este equipo, los usará.', mbInformation, MB_OK, IDOK);
end;
