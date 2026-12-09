$ErrorActionPreference = "Stop"

$source = Join-Path $PSScriptRoot "dist\PDFGrammarCorrector"
$executable = Join-Path $source "PDFGrammarCorrector.exe"
if (-not (Test-Path -LiteralPath $executable)) {
    throw "Desktop build not found. Run build_desktop.bat first."
}

$installRoot = Join-Path $env:LOCALAPPDATA "Programs\PDFGrammarCorrector"
$startMenuFolder = Join-Path $env:APPDATA "Microsoft\Windows\Start Menu\Programs\PDF Grammar Corrector"
$uninstallKeyPath = "HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\PDFGrammarCorrector"

$runningInstall = Get-CimInstance Win32_Process -Filter "Name = 'PDFGrammarCorrector.exe'" |
    Where-Object { $_.ExecutablePath -and $_.ExecutablePath.StartsWith($installRoot, [StringComparison]::OrdinalIgnoreCase) }
if ($runningInstall) {
    throw "Close PDF Grammar Corrector before installing an update."
}

if (Test-Path -LiteralPath $installRoot) {
    Remove-Item -LiteralPath $installRoot -Recurse -Force
}
New-Item -ItemType Directory -Path $installRoot -Force | Out-Null
Copy-Item -Path (Join-Path $source "*") -Destination $installRoot -Recurse -Force

$launcher = @'
$ErrorActionPreference = "Stop"
$candidates = @()
if ($env:JAVA_HOME) {
    $candidates += Join-Path $env:JAVA_HOME "bin\java.exe"
}
$pathJava = Get-Command java.exe -ErrorAction SilentlyContinue
if ($pathJava) {
    $candidates += $pathJava.Source
}
$candidates += Get-ChildItem `
    "$env:ProgramFiles\Eclipse Adoptium\jdk-*\bin\java.exe",
    "$env:ProgramFiles\Java\jdk-*\bin\java.exe",
    "$env:ProgramFiles\Microsoft\jdk-*\bin\java.exe" `
    -ErrorAction SilentlyContinue | Select-Object -ExpandProperty FullName

$javaExe = $null
foreach ($candidate in ($candidates | Select-Object -Unique)) {
    if (-not (Test-Path -LiteralPath $candidate)) {
        continue
    }
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $versionText = (& $candidate -version 2>&1 | Out-String)
    $ErrorActionPreference = $previousPreference
    if ($versionText -match 'version\s+"?(\d+)(?:\.(\d+))?') {
        $major = [int]$Matches[1]
        if ($major -eq 1 -and $Matches[2]) {
            $major = [int]$Matches[2]
        }
        if ($major -ge 17) {
            $javaExe = $candidate
            break
        }
    }
}

if (-not $javaExe) {
    Add-Type -AssemblyName PresentationFramework
    [System.Windows.MessageBox]::Show(
        "Java 17 or newer is required. Install a JDK 17+ or set JAVA_HOME, then try again.",
        "PDF Grammar Corrector"
    ) | Out-Null
    exit 1
}

$env:JAVA_HOME = Split-Path (Split-Path $javaExe -Parent) -Parent
$env:PATH = (Join-Path $env:JAVA_HOME "bin") + ";" + $env:PATH
Start-Process -FilePath (Join-Path $PSScriptRoot "PDFGrammarCorrector.exe") -WorkingDirectory $PSScriptRoot
'@
Set-Content -LiteralPath (Join-Path $installRoot "Launch-PDFGrammarCorrector.ps1") -Value $launcher -Encoding UTF8

$uninstaller = @'
$ErrorActionPreference = "SilentlyContinue"
$installRoot = $PSScriptRoot
$startMenuFolder = Join-Path $env:APPDATA "Microsoft\Windows\Start Menu\Programs\PDF Grammar Corrector"
Remove-Item -LiteralPath $startMenuFolder -Recurse -Force
Remove-Item -LiteralPath "HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\PDFGrammarCorrector" -Recurse -Force
$escapedRoot = $installRoot.Replace("'", "''")
Start-Process -FilePath powershell.exe -WindowStyle Hidden -ArgumentList @(
    "-NoProfile", "-ExecutionPolicy", "Bypass", "-Command",
    "Start-Sleep -Seconds 2; Remove-Item -LiteralPath '$escapedRoot' -Recurse -Force"
)
'@
Set-Content -LiteralPath (Join-Path $installRoot "Uninstall-PDFGrammarCorrector.ps1") -Value $uninstaller -Encoding UTF8

New-Item -ItemType Directory -Path $startMenuFolder -Force | Out-Null
$shell = New-Object -ComObject WScript.Shell
$shortcutTarget = Join-Path $env:SystemRoot "System32\WindowsPowerShell\v1.0\powershell.exe"
$arguments = '-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "' +
    (Join-Path $installRoot "Launch-PDFGrammarCorrector.ps1") + '"'
$shortcut = $shell.CreateShortcut((Join-Path $startMenuFolder "PDF Grammar Corrector.lnk"))
$shortcut.TargetPath = $shortcutTarget
$shortcut.Arguments = $arguments
$shortcut.WorkingDirectory = $installRoot
$shortcut.IconLocation = (Join-Path $installRoot "PDFGrammarCorrector.exe") + ",0"
$shortcut.Save()

$desktopShortcut = $shell.CreateShortcut((Join-Path ([Environment]::GetFolderPath("Desktop")) "PDF Grammar Corrector.lnk"))
$desktopShortcut.TargetPath = $shortcutTarget
$desktopShortcut.Arguments = $arguments
$desktopShortcut.WorkingDirectory = $installRoot
$desktopShortcut.IconLocation = (Join-Path $installRoot "PDFGrammarCorrector.exe") + ",0"
$desktopShortcut.Save()

$uninstallCommand = '"' + $shortcutTarget + '" -NoProfile -ExecutionPolicy Bypass -File "' +
    (Join-Path $installRoot "Uninstall-PDFGrammarCorrector.ps1") + '"'
New-Item -Path $uninstallKeyPath -Force | Out-Null
New-ItemProperty -Path $uninstallKeyPath -Name DisplayName -Value "PDF Grammar Corrector" -PropertyType String -Force | Out-Null
New-ItemProperty -Path $uninstallKeyPath -Name DisplayVersion -Value "1.0" -PropertyType String -Force | Out-Null
New-ItemProperty -Path $uninstallKeyPath -Name Publisher -Value "PDF Grammar Corrector" -PropertyType String -Force | Out-Null
New-ItemProperty -Path $uninstallKeyPath -Name InstallLocation -Value $installRoot -PropertyType String -Force | Out-Null
New-ItemProperty -Path $uninstallKeyPath -Name DisplayIcon -Value (Join-Path $installRoot "PDFGrammarCorrector.exe") -PropertyType String -Force | Out-Null
New-ItemProperty -Path $uninstallKeyPath -Name UninstallString -Value $uninstallCommand -PropertyType String -Force | Out-Null
New-ItemProperty -Path $uninstallKeyPath -Name NoModify -Value 1 -PropertyType DWord -Force | Out-Null
New-ItemProperty -Path $uninstallKeyPath -Name NoRepair -Value 1 -PropertyType DWord -Force | Out-Null
New-ItemProperty -Path $uninstallKeyPath -Name EstimatedSize -Value 80384 -PropertyType DWord -Force | Out-Null

Write-Output "Installed PDF Grammar Corrector."
Write-Output "Start Menu: $startMenuFolder"
Write-Output "Windows Installed apps: PDF Grammar Corrector"
