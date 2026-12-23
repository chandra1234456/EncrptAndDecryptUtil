# CryptoTool auto-update – setup & release guide

## How it works
1. On start the app (background thread) downloads `latest.json` from
   `https://github.com/chandra1234456/EncrptAndDecryptUtil/releases/latest/download/latest.json`.
2. If `version` is newer than the running version (`AppInfo.VERSION`), an update dialog shows current/latest version and release notes.
3. **Update Now** downloads the `.msi` with a progress bar, checks its SHA-256 against `latest.json`
   (mismatch: file deleted, nothing runs), closes the app, runs `msiexec /passive`, then relaunches CryptoTool.
4. **Remind Me Later** snoozes for 24 h. Checks happen at most every 6 h. `Ctrl+U` = manual check.
- HTTPS only. Only a verified `.msi` inside `%LOCALAPPDATA%\CryptoToolData\updates` is ever executed.
- Logs: `%LOCALAPPDATA%\CryptoToolData\logs\update.log`. State: `%LOCALAPPDATA%\CryptoToolData\update-state.properties`.
- Server URL is configurable (first match wins): `-Dcryptotool.update.url=...`, env `CRYPTOTOOL_UPDATE_URL`,
  `update.properties` (`update.url=...`) next to the installed `.exe` or in `%LOCALAPPDATA%\CryptoToolData`, then the default in `UpdateConfig.kt`.
- The GitHub repo must be **public** so users need no login to download.

## One-time setup
1. Install WiX Toolset 3.x (jpackage needs it for MSI): `choco install wixtoolset -y`, then reopen IntelliJ / the terminal.
2. Install GitHub CLI and log in: `winget install GitHub.cli`, then `gh auth login`.
3. Never change `$UpgradeUuid` in `build.ps1` (it lets a new MSI replace the old install).

## IntelliJ
- Run/debug the app as before (`SimpleUI`). The update check is skipped quietly when offline.
- Build buttons: **Run > Edit Configurations > + > PowerShell** (or Shell Script), working directory = project folder:
  - "Build EXE": script `build.ps1`
  - "Build Installer": script `build.ps1`, arguments `-Installer`
  - "Release": script `release.ps1`, arguments `-Notes "What's new" -Publish`

## Build commands
```
powershell -ExecutionPolicy Bypass -File build.ps1                 # dist\CryptoTool\CryptoTool.exe
powershell -ExecutionPolicy Bypass -File build.ps1 -Installer      # + dist\installer\CryptoTool-<ver>.msi
powershell -ExecutionPolicy Bypass -File release.ps1 -Notes "text"            # MSI + dist\release\latest.json
powershell -ExecutionPolicy Bypass -File release.ps1 -Notes "text" -Publish   # ... and upload to GitHub Releases
```

## Releasing a new version (e.g. 1.0.1)
1. Edit `VERSION` in `src/update/AppInfo.kt` to `"1.0.1"` (the only place).
2. Commit and push your code.
3. Run `release.ps1 -Notes "..." -Publish`. It builds the MSI, computes the SHA-256, writes `latest.json`
   and creates GitHub release `v1.0.1` with both files attached.
4. The URL uses `releases/latest/download/`, so every installed app sees 1.0.1 on its next start.
   (Manual alternative: create release `v1.0.1` on github.com and upload `dist\release\*.msi` and `latest.json`.)

## First-time distribution
Run `release.ps1 -Publish` once at 1.0.0, then give users `CryptoTool-1.0.0.msi` (per-user install, no admin rights,
Start menu + desktop shortcut).

## Test an update 1.0.0 -> 1.0.1 (no GitHub needed)
1. `build.ps1 -Installer` at 1.0.0, install `dist\installer\CryptoTool-1.0.0.msi`.
2. Set `AppInfo.VERSION = "1.0.1"`, run `release.ps1 -Notes "Test"` (no -Publish). Output: `dist\release\`.
3. `cd dist\release` then `python -m http.server 8765 --bind 127.0.0.1`.
   Edit `latest.json` so `url` is `http://127.0.0.1:8765/CryptoTool-1.0.1.msi`.
4. Create `%LOCALAPPDATA%\CryptoToolData\update.properties` with `update.url=http://127.0.0.1:8765/latest.json`, and add
   `java-options=-Dcryptotool.update.allowLocalHttp=true` under `[JavaOptions]` in
   `%LOCALAPPDATA%\CryptoTool\app\CryptoTool.cfg`. Delete `update-state.properties` to skip the 6 h throttle.
5. Start CryptoTool: the dialog appears. Click **Update Now**: progress bar, app closes, installer runs, 1.0.1 opens (title bar shows v1.0.1).
6. Failure tests: change `sha256` in `latest.json` (checksum error, nothing installed); stop the server mid-download ("Download failed" + Retry).
