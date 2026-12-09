# PDF Grammar Corrector

A local desktop app that checks selectable English text in PDF files, applies LanguageTool's top-ranked grammar and spelling suggestions, and creates a clean, simple-layout PDF. The original PDF is never sent to an external service. Findings without usable suggestions or overlapping corrections are left unchanged; review the corrected document before sharing it.

The Flask backend is in `APP\app.py`; the HTML templates and static assets remain in the project-level `templates` and `static` folders.

An experimental Android project is in `android`. Its current embedded LanguageTool runtime has an Android XML-parser incompatibility, so PDF correction is not working on Android yet. The Windows desktop app is the working version. Android build and Play Store preparation notes are in `android\README.md`.

## Requirements

- Python 3.10 or newer
- Java 17 or newer for the local LanguageTool grammar engine
- Microsoft Edge WebView2 Runtime for the desktop window (included on most Windows 10/11 systems)
- Internet access the first time LanguageTool starts so it can download its local engine (about 260 MB)

Scanned/image-only PDFs, password-protected PDFs, and non-English text are not supported. Use OCR first for scanned documents. Files are limited to 12 MB, 100 pages, and 250,000 extracted characters.

## Build the Windows desktop app

Install Python 3.10+ and Java 17+, then double-click `build_desktop.bat`. It creates an isolated Python environment, installs the app and packaging dependencies, and builds the app.

When it finishes, open:

```text
dist\PDFGrammarCorrector\PDFGrammarCorrector.exe
```

The app opens in its own desktop window; you do not need to use VS Code or a separate browser. Keep Java 17+ installed. The first correction downloads the local LanguageTool engine (about 260 MB), which can take several minutes; keep the app window open while it finishes. Later corrections use the downloaded engine.

The build script checks whether the `java` command on `PATH` is version 17 or newer. Before using correction, you can also check `java -version` in PowerShell. If an older Java is selected, set `JAVA_HOME` to the JDK 17 installation and put its `bin` directory before older Java entries in `PATH`, then restart the app.

### Install it in Windows

After building the desktop app, run `install_windows.ps1` in PowerShell. It installs the app for your Windows account, adds Start Menu and desktop shortcuts, and registers it in **Settings > Apps > Installed apps**. It does not require administrator access. To remove it, use the app's uninstall option in Windows Settings.

## Run from Python

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe desktop.py
```

The same desktop window opens without creating an executable.

## Tests

```powershell
.\.venv\Scripts\python.exe -m unittest discover -s tests
```

The generated PDF uses a straightforward, reflowed text layout rather than preserving the source page design.
