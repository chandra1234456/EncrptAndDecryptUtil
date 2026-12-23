# CryptoTool

A Windows desktop utility (Kotlin + Swing) to encrypt and decrypt text with AES, format JSON/XML, and update itself
from GitHub Releases.

**Download the app:** [latest installer and release notes](https://github.com/chandra1234456/EncrptAndDecryptUtil/releases/latest)

## Contents
1. [Features](#features)
2. [Requirements](#requirements)
   - [Download links](#download-links)
3. [WiX setup](#wix-setup)
4. [Git and GitHub CLI setup](#git-and-github-cli-setup)
5. [Build](#build)
6. [Release a new version](#release-a-new-version)
7. [MSI setup: install, update, uninstall](#msi-setup-install-update-uninstall)
8. [Auto-update](#auto-update)
9. [Troubleshooting](#troubleshooting)
10. [Project layout](#project-layout)

## Features
- Encrypt / decrypt (`Ctrl+Enter` encrypts).
- Accepts cipher text copied from JSON: `\/`, quotes, commas and a `"field":` name are removed before decrypting.
- JSON formatting keeps `null` fields; XML formatting; long text wraps.
- Logs panel.
- Auto-update with checksum verification (`Ctrl+U` checks manually).

## Requirements
| Tool | Used for |
|---|---|
| Windows 10/11, 64-bit | running and building |
| JDK 17 (`C:\Program Files\Java\jdk-17.0.3.1`) | `java`, `jar`, `jpackage` |
| IntelliJ IDEA Community 2025.2.5 | editing; its bundled Kotlin compiler is used by the build |
| Kotlin stdlib 2.2.20 in `%USERPROFILE%\.m2` | compile and packaging |
| Python 3 | creates `CryptoTool.ico` during the build |
| WiX Toolset 3.x | building the `.msi` installer |
| Git and GitHub CLI | publishing releases |

Libraries are in `libs/` (Gson, Jackson). The JDK, IntelliJ and stdlib paths are written at the top of `build.ps1`;
edit them if yours differ.

End users need none of this. The installer includes its own Java runtime.

### Download links
| Tool | Link |
|---|---|
| JDK 17 | https://www.oracle.com/java/technologies/javase/jdk17-archive-downloads.html |
| IntelliJ IDEA | https://www.jetbrains.com/idea/download/ |
| Python 3 | https://www.python.org/downloads/windows/ |
| Git | https://git-scm.com/download/win |
| GitHub CLI | https://cli.github.com |
| WiX Toolset 3.14 | https://github.com/wixtoolset/wix3/releases |
| Kotlin stdlib 2.2.20 | https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.2.20/ |

## WiX setup
1. Press the Windows key, open **Turn Windows features on or off**, tick **.NET Framework 3.5** and click OK.
2. Download `wix314.exe` from https://github.com/wixtoolset/wix3/releases and install it.
   Use WiX **3.x**; JDK 17's `jpackage` does not work with WiX 4 or 5.
3. Add WiX to your user PATH (PowerShell, once):
   ```powershell
   [Environment]::SetEnvironmentVariable('Path', [Environment]::GetEnvironmentVariable('Path','User').TrimEnd(';') + ';C:\Program Files (x86)\WiX Toolset v3.14\bin', 'User')
   ```
4. Restart IntelliJ, then check:
   ```powershell
   candle.exe -?
   ```

## Git and GitHub CLI setup
1. Install Git (https://git-scm.com/download/win).
2. Install GitHub CLI: `winget install --id GitHub.cli` (or download from https://cli.github.com).
3. Restart IntelliJ, then sign in:
   ```powershell
   gh auth login
   ```
   Choose **GitHub.com** → **HTTPS** → authenticate Git: **Yes** → **Login with a web browser**.
4. Let Git use that sign-in:
   ```powershell
   gh auth setup-git
   ```
5. Check: `gh auth status`, then `git push`.

If you use a token instead of the browser: a classic token needs `repo`, `workflow` and `read:org`; a fine-grained
token needs **Contents: Read and write** on this repository. Never put a token in a file, a commit or a chat.

The repository must stay **public**, otherwise installed apps cannot download updates.

## Build
Run from the project folder. Close CryptoTool first (including the installed one).

```powershell
# portable app folder: dist\CryptoTool\CryptoTool.exe
powershell -ExecutionPolicy Bypass -File build.ps1

# also the installer: dist\installer\CryptoTool-<version>.msi
powershell -ExecutionPolicy Bypass -File build.ps1 -Installer
```

The script deletes the old `build` and `dist` folders itself.

IntelliJ one-click: **Run → Edit Configurations → + → PowerShell** (or Shell Script), script `build.ps1`,
working directory = project folder.

To run while developing, start `SimpleUI` from IntelliJ.

## Release a new version
1. Change `VERSION` in `src/update/AppInfo.kt` (for example `1.0.0` → `1.0.1`). This is the only place.
2. Commit and push:
   ```powershell
   git add -A
   git commit -m "Release 1.0.1"
   git push
   ```
3. Build and publish:
   ```powershell
   powershell -ExecutionPolicy Bypass -File release.ps1 -Notes "What changed" -Publish
   ```
   Without `-Publish` it only builds `dist\release\` and uploads nothing.
4. Wait for `Published https://github.com/.../releases/tag/v1.0.1`. The installer step takes a few minutes.

The script creates the GitHub release with the `.msi` and `latest.json` (version, download URL, SHA-256, notes).

Rules:
- Always raise the version. A rebuilt file under the same number is not seen as an update.
- Never change `$UpgradeUuid` in `build.ps1`; it lets a new installer replace the old one.

## MSI setup: install, update, uninstall

### Build the MSI
1. Complete [WiX setup](#wix-setup).
2. Close CryptoTool.
3. Run `powershell -ExecutionPolicy Bypass -File build.ps1 -Installer`.
4. The installer is `dist\installer\CryptoTool-<version>.msi`.

### Install (new users)
1. Download `CryptoTool-<version>.msi` from the
   [latest release](https://github.com/chandra1234456/EncrptAndDecryptUtil/releases/latest).
2. Double-click it. If Windows shows "Windows protected your PC" (the file is unsigned), click **More info → Run anyway**.
3. A short progress bar appears and closes. There is no "Finished" screen.
4. Open **CryptoTool** from the Desktop or Start menu.

It installs for the current user only (no admin rights) to `%LOCALAPPDATA%\CryptoTool`.
Java, WiX and a GitHub account are not needed.

### Update (existing users)
No manual download: the app offers the new version itself (see [Auto-update](#auto-update)).
Users of a copied `dist\CryptoTool` folder or an older `.exe` should install the `.msi` once.

### Uninstall
Close CryptoTool, open **Add or remove programs**, find **CryptoTool** and click **Uninstall**.

## Auto-update
1. At startup (at most every 6 hours) the app reads
   `https://github.com/chandra1234456/EncrptAndDecryptUtil/releases/latest/download/latest.json`.
2. If the version is newer, a dialog shows current and latest version and release notes.
3. **Update Now** downloads the installer, verifies SHA-256, closes the app, installs and reopens.
   **Remind Me Later** waits 24 hours.

Only HTTPS is accepted, and only a verified `.msi` is run. Logs: `%LOCALAPPDATA%\CryptoToolData\logs\update.log`.

Changing the server, and testing an update locally: see [docs/UPDATES.md](docs/UPDATES.md).

## Troubleshooting
| Problem | Fix |
|---|---|
| `candle.exe` / `gh` not recognized | Restart IntelliJ, or run `$env:Path = [Environment]::GetEnvironmentVariable('Path','Machine') + ';' + [Environment]::GetEnvironmentVariable('Path','User')` |
| `CryptoTool.exe is still running` | Close every CryptoTool window |
| `Could not delete dist` | Close CryptoTool and Explorer windows on `dist` |
| `git push` returns 403 | Sign in again (`gh auth login`), then `gh auth setup-git`; check the token's write access |
| "Another version of this product is already installed" | Same version already installed; uninstall it in **Add or remove programs**, or raise the version |
| App does not start on another PC | Use the `.msi`; 64-bit Windows only; check antivirus quarantine |
| No update offered | Press `Ctrl+U`; check the new release has a higher version and includes `latest.json` |

## Project layout
| Path | Content |
|---|---|
| `src/Simple UI.kt` | main window (`SimpleUI`), theme, dialogs |
| `src/UpdateDialog.kt` | update window |
| `src/update/` | version, settings, check, download, verify, install |
| `src/util/` | encryption, JSON colouring, toast |
| `build.ps1` | builds the `.exe` and `.msi` |
| `release.ps1` | builds and publishes a release |
| `docs/UPDATES.md` | update system details and local testing |
