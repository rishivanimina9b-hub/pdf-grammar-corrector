@echo off
setlocal
cd /d "%~dp0"

if not exist ".venv\Scripts\python.exe" (
  python --version >nul 2>nul
  if errorlevel 1 (
    echo Python 3.10 or newer was not found on PATH.
    echo Install Python and enable "Add python.exe to PATH", then reopen this file.
    pause
    exit /b 1
  )

  python -m venv .venv
  if errorlevel 1 exit /b 1
)

".venv\Scripts\python.exe" -c "import re,shutil,subprocess,sys; p=shutil.which('java'); r=subprocess.run([p,'-version'],capture_output=True,text=True) if p else None; s=(r.stderr+r.stdout) if r else ''; m=re.search(r'version\s+(\d+)(?:\.(\d+))?',s.replace(chr(34),'')); v=int(m.group(2) if m and m.group(1)=='1' else m.group(1)) if m else 0; sys.exit(0 if v.__ge__(17) else 1)"
if errorlevel 1 (
  echo Warning: Java 17 or newer was not found on PATH. Grammar correction will not work until Java 17+ is selected.
  echo Run java -version in PowerShell and put your JDK 17+ bin directory first in PATH.
)

".venv\Scripts\python.exe" -m pip install --upgrade pip
if errorlevel 1 exit /b 1

".venv\Scripts\python.exe" -m pip install -r requirements.txt pyinstaller
if errorlevel 1 exit /b 1

rem Keep JDK DLLs out of PyInstaller's dependency search.
set "PATH=%SystemRoot%\System32;%SystemRoot%;%SystemRoot%\System32\Wbem;%CD%\.venv\Scripts"
".venv\Scripts\python.exe" -m PyInstaller --noconfirm --clean --windowed --name PDFGrammarCorrector --add-data "templates;templates" --add-data "static;static" --collect-all webview --collect-all pythonnet --collect-all clr_loader desktop.py
if errorlevel 1 exit /b 1

echo.
echo Desktop app created at: %CD%\dist\PDFGrammarCorrector\PDFGrammarCorrector.exe
echo.
pause
