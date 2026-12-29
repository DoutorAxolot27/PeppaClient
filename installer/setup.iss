; Instalador do Peppa Client (Inno Setup 6).
; Não rode este arquivo direto: use  .\gradlew.bat installerWindows
; O Gradle passa a versão (do build.gradle), a pasta do app (jpackage) e a pasta de saída.
;
; Instala só para o usuário (sem administrador) em %LOCALAPPDATA%\PeppaClient.
; Os dados do launcher ficam em %APPDATA%\.peppaclient: atualizar, reinstalar ou desinstalar não apaga nada.

#ifndef AppVersion
  #error Rode pelo Gradle: .\gradlew.bat installerWindows
#endif

#define AppName "Peppa Client"
#define AppExe "PeppaClient.exe"

[Setup]
; Este ID identifica o Peppa Client no Windows: nunca mude (senão a versão nova não substitui a antiga).
AppId={{6F1E3C2A-8B4D-4E7A-9C1F-50A9D2E7B3C4}
AppName={#AppName}
AppVersion={#AppVersion}
AppVerName={#AppName} {#AppVersion}
AppPublisher=APSO Studio
AppPublisherURL=https://emgngroup.com/apso/
AppSupportURL=https://github.com/DoutorAxolot27/PeppaClient
AppUpdatesURL=https://github.com/DoutorAxolot27/PeppaClient/releases
VersionInfoVersion={#AppVersion}
VersionInfoCompany=APSO Studio
VersionInfoDescription={#AppName} - instalador
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=
DefaultDirName={localappdata}\PeppaClient
DisableDirPage=auto
DefaultGroupName={#AppName}
DisableProgramGroupPage=yes
UninstallDisplayName={#AppName}
UninstallDisplayIcon={app}\{#AppExe}
SetupIconFile={#SourcePath}\..\src\main\packaging\peppa.ico
OutputDir={#OutputDir}
OutputBaseFilename=PeppaClient_{#AppVersion}_x64-setup
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
; Não usa a lista do Windows ("aplicativos usando arquivos"): ela mostrava o Peppa duas vezes e até o
; navegador. O instalador fecha só o Peppa Client desta pasta, sozinho (ver [Code]).
CloseApplications=no
RestartApplications=no
ShowLanguageDialog=auto

[Languages]
Name: "ptbr"; MessagesFile: "compiler:Languages\BrazilianPortuguese.isl"
Name: "en"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked

[InstallDelete]
; Atualização: limpa só a pasta do app (jars da versão antiga). Os dados em %APPDATA%\.peppaclient não são tocados.
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\{#AppName}"; Filename: "{app}\{#AppExe}"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\{#AppExe}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#AppExe}"; Description: "{cm:LaunchProgram,{#AppName}}"; Flags: nowait postinstall skipifsilent
; Botão Atualizar do launcher (/RELAUNCH=1): instala sem perguntas e abre a versão nova na mesma pasta de dados.
Filename: "{app}\{#AppExe}"; Parameters: "{code:RelaunchArgs}"; Flags: nowait; Check: IsLauncherUpdate

[Code]
function IsLauncherUpdate(): Boolean;
begin
  Result := ExpandConstant('{param:RELAUNCH|0}') = '1';
end;

function RelaunchArgs(Param: String): String;
var
  Home: String;
begin
  Home := ExpandConstant('{param:PEPPAHOME|}');
  if Home = '' then
    Result := ''
  else
    Result := '--home "' + Home + '"';
end;

{ Fecha o Peppa Client instalado nesta pasta (só ele: nada de navegador nem outro programa).
  Primeiro pede para fechar normalmente (salva tudo e avisa "offline"); se não fechar em alguns segundos, força.
  O jogo aberto não é afetado: ele roda em outro programa (java), fora desta pasta. }
procedure CloseRunningPeppa(Dir: String);
var
  Cmd: String;
  Code: Integer;
begin
  Cmd := '$d = ''' + Dir + '\'';' +
    '$p = Get-Process PeppaClient -ErrorAction SilentlyContinue | Where-Object { $_.Path -and $_.Path.StartsWith($d, [StringComparison]::OrdinalIgnoreCase) };' +
    'if (-not $p) { exit 0 };' +
    '$p | ForEach-Object { [void]$_.CloseMainWindow() };' +
    'for ($i = 0; $i -lt 20; $i++) { Start-Sleep -Milliseconds 400; if (-not ($p | Where-Object { -not $_.HasExited })) { exit 0 } };' +
    '$p | Where-Object { -not $_.HasExited } | Stop-Process -Force';
  Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'),
    '-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -Command "' + Cmd + '"',
    '', SW_HIDE, ewWaitUntilTerminated, Code);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  CloseRunningPeppa(ExpandConstant('{app}'));
  Result := '';
end;

function InitializeUninstall(): Boolean;
begin
  CloseRunningPeppa(ExpandConstant('{app}'));
  Result := True;
end;
