; ChairPlay's installer, built by `./gradlew installer -Pchairplay.version=X.Y.Z` (gradle/installer.gradle.kts), which
; passes AppVersion, SourceDir (the jpackage app image), OutputDir and AppData (the app's data, ';' between names).
;
; ChairPlay keeps its data next to its exe (settings, controls and window files, identity.properties, pairings\,
; offline-mfi\, carplay-icon.png, logs\, screenshots\, ChairPlay.lock, and cache\ with the USB GPS developer tools).
; Optional MfiSourceDir supplies an initial MFi pair. Otherwise the installer ships no user data and deletes only the
; program folders app\, runtime\ and helper\ before an update: a lost identity or pairing makes the iPhone see a new car.
; Uninstalling asks whether to delete the data too, No by default and in a silent run.

#ifndef AppVersion
  #error Pass the version: ISCC /DAppVersion=X.Y.Z
#endif
; The setup file's own version takes numbers only: a pre-release (1.1.0-rc1) passes its X.Y.Z here.
#ifndef AppNumericVersion
  #define AppNumericVersion AppVersion
#endif
#ifndef SourceDir
  #error Pass the app image: ISCC /DSourceDir=<build\jpackage\ChairPlay>
#endif
#ifndef OutputDir
  #define OutputDir "."
#endif
#ifndef AppData
  #error Pass the app's data: ISCC /DAppData=settings.properties;pairings;...
#endif

[Setup]
; Fixed for good: it is how a newer installer finds and updates an existing install.
AppId={{25CBBAE6-C3C2-48CB-AB46-25D3386168D8}
AppName=ChairPlay
AppVersion={#AppVersion}
VersionInfoVersion={#AppNumericVersion}
AppPublisher=Oleksiy Strelets
; Per user and without admin rights: the app writes its data into its own folder.
DefaultDirName={localappdata}\Programs\ChairPlay
DisableDirPage=yes
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
; Never let Windows close a running ChairPlay: a hard stop leaves the iPhone ignoring new sessions. [Code] closes it
; gracefully instead, and asks the user when that does not work.
CloseApplications=no
RestartApplications=no
SetupIconFile=..\chairplay.ico
UninstallDisplayIcon={app}\ChairPlay.exe
; Installed apps shows the version in its own column: the name goes without it.
UninstallDisplayName=ChairPlay
WizardStyle=modern
OutputDir={#OutputDir}
OutputBaseFilename=ChairPlay-{#AppVersion}-setup

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked

; Jars and runtime modules a newer version dropped must not linger. Never a wildcard on {app} itself: the data is there.
[InstallDelete]
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"
; The USB GPS helper (a PyInstaller folder): a newer one's files replace the older ones whole.
Type: filesandordirs; Name: "{app}\helper"

[Files]
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
#ifdef MfiSourceDir
Source: "{#MfiSourceDir}\identity.pk8"; DestDir: "{app}\offline-mfi"; Flags: onlyifdoesntexist uninsneveruninstall; Check: InstallBundledMfi
Source: "{#MfiSourceDir}\certificate.p7b"; DestDir: "{app}\offline-mfi"; Flags: onlyifdoesntexist uninsneveruninstall; Check: InstallBundledMfi
#endif

[Icons]
; The app's ID, which the running app takes too (WindowsToast.claimAppId), so its windows group under these shortcuts.
Name: "{autoprograms}\ChairPlay"; Filename: "{app}\ChairPlay.exe"; AppUserModelID: "NumberOneBot.ChairPlay"
Name: "{autodesktop}\ChairPlay"; Filename: "{app}\ChairPlay.exe"; Tasks: desktopicon; AppUserModelID: "NumberOneBot.ChairPlay"

[Registry]
; The app registers its ID for the update toast itself (WindowsToast.kt); uninstalling removes it.
Root: HKCU; Subkey: "Software\Classes\AppUserModelId\NumberOneBot.ChairPlay"; Flags: uninsdeletekey dontcreatekey
; So does it the chairplay: links of a call's notification's buttons (WindowsToast.kt).
Root: HKCU; Subkey: "Software\Classes\chairplay"; Flags: uninsdeletekey dontcreatekey

[Run]
Filename: "{app}\ChairPlay.exe"; Description: "{cm:LaunchProgram,ChairPlay}"; Flags: postinstall nowait skipifsilent

[Code]
const
  GENERIC_READ = $80000000;
  OPEN_EXISTING = 3;
  INVALID_HANDLE_VALUE = -1;
  ERROR_SHARING_VIOLATION = 32;
  // Ending the CarPlay session takes seconds (about 8 here); past this the user is asked to close ChairPlay.
  CloseWaitMillis = 15000;
  RunningMessage = 'ChairPlay is running. Close its window, then click Retry.';
  DeleteDataQuestion = 'Also delete your ChairPlay settings, iPhone pairings, and MFi files?' + #13#10#13#10 +
    'Keep them to install ChairPlay again later without setting it up again.';

function CreateFile(lpFileName: String; dwDesiredAccess, dwShareMode, lpSecurityAttributes,
  dwCreationDisposition, dwFlagsAndAttributes: Cardinal; hTemplateFile: THandle): THandle;
external 'CreateFileW@kernel32.dll stdcall';

function CloseHandle(hObject: THandle): Boolean;
external 'CloseHandle@kernel32.dll stdcall';

#ifdef MfiSourceDir
var
  BundledMfiAllowed: Boolean;

function InstallBundledMfi(): Boolean;
begin
  Result := BundledMfiAllowed;
end;
#endif

// A running ChairPlay holds ChairPlay.lock open from start to the end of its graceful shutdown, so opening it with no
// sharing fails with a sharing violation. A missing file or folder means no run.
function IsRunning(): Boolean;
var
  Handle: THandle;
begin
  Handle := CreateFile(ExpandConstant('{app}\ChairPlay.lock'), GENERIC_READ, 0, 0, OPEN_EXISTING,
    FILE_ATTRIBUTE_NORMAL, 0);
  if Handle = INVALID_HANDLE_VALUE then
    Result := DLLGetLastError() = ERROR_SHARING_VIOLATION
  else begin
    CloseHandle(Handle);
    Result := False;
  end;
end;

// Asks until ChairPlay is closed; False when the user cancels (and in a silent run with suppressed messages).
function WaitUntilClosed(): Boolean;
begin
  Result := True;
  while Result and IsRunning() do
    Result := SuppressibleMsgBox(RunningMessage, mbError, MB_RETRYCANCEL, IDCANCEL) = IDRETRY;
end;

// Closes the ChairPlay running from {app} as its own exit does: a WM_CLOSE to one of its windows (class GLFW30: CarPlay's,
// the AltScreen's or the controls', each ends the app), and the app ends the CarPlay session and lets go of
// ChairPlay.lock before it exits. The window is found by its class and process, shown or hidden: taskkill without /F
// picks the window itself, and with ChairPlay in the system tray, every window of it hidden, its WM_CLOSE went to a
// hidden window of the graphics driver and did nothing (2026-11-30). taskkill stays for a copy that has no window yet.
// Only one copy runs at a time. Started from Explorer, jpackage's launcher runs that copy as two ChairPlay.exe: itself,
// waiting, and the app as its child. Only the app is closed, the ChairPlay.exe that is no other's parent: a WM_CLOSE to
// the launcher breaks its message loop ("GetMessage() failed", error 1400), and its message box then holds
// ChairPlay.exe. The launcher ends with the app. Waits up to CloseWaitMillis for both to exit; Exec keeps the window
// answering meanwhile. A copy still running is left to WaitUntilClosed.
procedure StopRunning();
var
  ResultCode: Integer;
begin
  Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'), Format('-NoProfile -NonInteractive -Command ' +
    '"$all = @(Get-CimInstance Win32_Process | Where-Object Name -eq ''ChairPlay.exe''); ' +
    '$apps = @($all | Where-Object { $all.ParentProcessId -notcontains $_.ProcessId }); ' +
    'Add-Type -TypeDefinition ''using System; using System.Text; using System.Runtime.InteropServices; ' +
    'namespace ChairPlaySetup { public static class Closer { delegate bool Each(IntPtr window, IntPtr data); ' +
    '[DllImport(\"user32.dll\")] static extern bool EnumWindows(Each each, IntPtr data); ' +
    '[DllImport(\"user32.dll\")] static extern uint GetWindowThreadProcessId(IntPtr window, out uint process); ' +
    '[DllImport(\"user32.dll\", CharSet = CharSet.Unicode)] static extern int GetClassName(IntPtr window, StringBuilder name, int size); ' +
    '[DllImport(\"user32.dll\")] static extern bool PostMessage(IntPtr window, uint message, IntPtr w, IntPtr l); ' +
    'public static bool Close(uint process) { IntPtr found = IntPtr.Zero; EnumWindows((window, data) => { uint owner; ' +
    'GetWindowThreadProcessId(window, out owner); StringBuilder name = new StringBuilder(64); GetClassName(window, name, 64); ' +
    'if (owner == process && name.ToString() == \"GLFW30\") { found = window; return false; } return true; }, IntPtr.Zero); ' +
    'return found != IntPtr.Zero && PostMessage(found, 16, IntPtr.Zero, IntPtr.Zero); } } }''; ' +
    'foreach ($app in $apps) { if (-not [ChairPlaySetup.Closer]::Close($app.ProcessId)) { taskkill.exe /PID $app.ProcessId } }; ' +
    'Wait-Process -Name ChairPlay -Timeout %d -ErrorAction SilentlyContinue"', [CloseWaitMillis div 1000]),
    '', SW_HIDE, ewWaitUntilTerminated, ResultCode);
end;

// Setup closes ChairPlay on a page of its own, after the user chose to install.
procedure CloseRunning();
var
  Progress: TOutputProgressWizardPage;
begin
  if not IsRunning() then
    Exit;
  Progress := CreateOutputProgressPage('Closing ChairPlay', 'ChairPlay is ending the CarPlay session.');
  Progress.ProgressBar.Style := npbstMarquee;
  Progress.Show();
  try
    StopRunning();
  finally
    Progress.Hide();
  end;
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
#ifdef MfiSourceDir
  // Decide once for the whole pair, before either file is copied. Never complete a different user's partial pair.
  BundledMfiAllowed :=
    not FileExists(ExpandConstant('{app}\offline-mfi\identity.pk8')) and
    not FileExists(ExpandConstant('{app}\offline-mfi\certificate.p7b')) and
    not DirExists(ExpandConstant('{app}\offline-mfi\identity.pk8')) and
    not DirExists(ExpandConstant('{app}\offline-mfi\certificate.p7b'));
#endif
  CloseRunning();
  if WaitUntilClosed() then
    Result := ''
  else
    Result := 'ChairPlay is running. Close its window, then run Setup again.';
end;

// Uninstall closes ChairPlay only once the user confirmed it, in the uninstall's own window, before any file goes.
procedure CloseRunningForUninstall();
begin
  if not IsRunning() then
    Exit;
  UninstallProgressForm.StatusLabel.Caption := 'Closing ChairPlay...';
  StopRunning();
  WaitUntilClosed();
end;

// The data the build names ({#AppData}), each a file or a folder in {app}; then {app} itself if nothing else is left.
procedure DeleteData();
var
  Names, Name, Path: String;
  Split: Integer;
begin
  Names := '{#AppData}' + ';';
  while Names <> '' do begin
    Split := Pos(';', Names);
    Name := Copy(Names, 1, Split - 1);
    Names := Copy(Names, Split + 1, Length(Names));
    if Name <> '' then begin
      Path := ExpandConstant('{app}\' + Name);
      if DirExists(Path) then
        DelTree(Path, True, True, True)
      else
        DeleteFile(Path);
    end;
  end;
  RemoveDir(ExpandConstant('{app}'));
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
begin
  if CurUninstallStep = usUninstall then
    CloseRunningForUninstall();
  if CurUninstallStep = usPostUninstall then
    if SuppressibleMsgBox(DeleteDataQuestion, mbConfirmation, MB_YESNO or MB_DEFBUTTON2, IDNO) = IDYES then
      DeleteData();
end;
