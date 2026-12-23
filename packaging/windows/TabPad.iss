#ifndef AppVersion
  #define AppVersion "1.0.0"
#endif
#ifndef RepoRoot
  #define RepoRoot "..\.."
#endif
#ifndef ExePath
  #define ExePath RepoRoot + "\dist\TabPad-v" + AppVersion + "-Windows-x64.exe"
#endif
#ifndef OutputDir
  #define OutputDir RepoRoot + "\dist_release"
#endif
#ifndef OutputBase
  #define OutputBase "TabPad-v" + AppVersion + "-Windows-x64-Setup"
#endif

[Setup]
AppId={{4E1C7B92-72E1-4F90-914D-94B0A888B102}
AppName=TabPad Windows Setup Assistant
AppVersion={#AppVersion}
AppPublisher=MayankSutradhar0305
AppPublisherURL=https://github.com/MayankSutradhar0305/TabPad
DefaultDirName={autopf}\TabPad
DefaultGroupName=TabPad
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
OutputDir={#OutputDir}
OutputBaseFilename={#OutputBase}
SetupIconFile={#RepoRoot}\windows\tabpad.ico
UninstallDisplayIcon={app}\TabPad-Setup-Helper.exe
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
CloseApplications=yes

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "Create a Desktop shortcut (recommended)"; GroupDescription: "Shortcuts:"

[Files]
Source: "{#ExePath}"; DestDir: "{app}"; DestName: "TabPad-Setup-Helper.exe"; Flags: ignoreversion

[Icons]
Name: "{group}\TabPad Setup & MIDI Tester"; Filename: "{app}\TabPad-Setup-Helper.exe"
Name: "{group}\Uninstall TabPad Windows Assistant"; Filename: "{uninstallexe}"
Name: "{autodesktop}\TabPad Setup Helper"; Filename: "{app}\TabPad-Setup-Helper.exe"; Tasks: desktopicon

[Run]
Filename: "netsh"; Parameters: "advfirewall firewall delete rule name=""TabPad Wi-Fi MIDI"""; Flags: runhidden; Check: IsAdminInstallMode
Filename: "netsh"; Parameters: "advfirewall firewall add rule name=""TabPad Wi-Fi MIDI"" dir=in action=allow protocol=UDP localport=5004,5005,5353 profile=private,domain"; Flags: runhidden; Check: IsAdminInstallMode
Filename: "{app}\TabPad-Setup-Helper.exe"; Description: "Open TabPad Setup & Live MIDI Tester now"; Flags: nowait postinstall skipifsilent

[UninstallRun]
Filename: "netsh"; Parameters: "advfirewall firewall delete rule name=""TabPad Wi-Fi MIDI"""; Flags: runhidden; RunOnceId: "TabPadFirewallCleanup"; Check: IsAdminInstallMode
