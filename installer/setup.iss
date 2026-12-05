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
AppPublisherURL=https://apso.emgngroup.com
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
CloseApplications=yes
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
