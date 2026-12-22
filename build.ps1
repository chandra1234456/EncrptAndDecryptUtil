# Builds CryptoTool.
#   .\build.ps1             -> dist\CryptoTool\CryptoTool.exe          (portable app folder, for quick testing)
#   .\build.ps1 -Installer  -> also dist\installer\CryptoTool-<ver>.msi (needs WiX Toolset 3.x, see docs\UPDATES.md)
# Run:  powershell -ExecutionPolicy Bypass -File build.ps1 [-Installer]
param([switch]$Installer)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$J    = 'C:\Program Files\Java\jdk-17.0.3.1\bin'
$lib  = 'D:\IntelliJ IDEA Community Edition 2025.2.5\plugins\Kotlin\kotlinc\lib'
$std  = "$env:USERPROFILE\.m2\repository\org\jetbrains\kotlin\kotlin-stdlib\2.2.20\kotlin-stdlib-2.2.20.jar"
$libs = "libs\gson-2.14.0.jar;libs\jackson-databind-3.1.2.jar"
# Fixed forever: lets each new MSI upgrade the previously installed one. Never change this GUID.
$UpgradeUuid = '6f1c2b0e-8d3a-4c57-9b61-2e4a7d9f1a35'

# Version comes from src\update\AppInfo.kt (single source of truth)
$m = Select-String -Path src\update\AppInfo.kt -Pattern 'VERSION\s*=\s*"(\d+(\.\d+){0,2})"'
if (-not $m) { throw 'Could not read VERSION from src\update\AppInfo.kt' }
$Version = $m.Matches[0].Groups[1].Value
Write-Host "Building CryptoTool $Version"

if (Get-Process CryptoTool -ErrorAction SilentlyContinue) { throw 'CryptoTool.exe is still running - close it and run the build again.' }
Remove-Item build, dist -Recurse -Force -ErrorAction SilentlyContinue
if (Test-Path dist) { throw 'Could not delete dist - close CryptoTool.exe / Explorer windows on that folder.' }
New-Item -ItemType Directory build\jar, build\input, build\icons | Out-Null

# 1. compile Kotlin
$files = (Get-ChildItem src -Recurse -Filter *.kt).FullName
$cp = (Get-ChildItem $lib -Filter *.jar).FullName -join ';'
& "$J\java.exe" -cp $cp org.jetbrains.kotlin.cli.jvm.K2JVMCompiler @files -no-stdlib -cp "$libs;$std" -d build\jar -jvm-target 17
if ($LASTEXITCODE) { throw 'compile failed' }

# 2. regenerate icon (CryptoTool.ico) from AppIcon
& "$J\java.exe" -cp "build\jar;$std" AppIcon build\icons
python -c "import struct;S=[16,32,48,64,128,256];D=[open(f'build/icons/icon{s}.png','rb').read() for s in S];o=struct.pack('<HHH',0,1,len(S));f=6+16*len(S)
for s,d in zip(S,D):o+=struct.pack('<BBBBHHII',s%256,s%256,0,0,1,32,len(d),f);f+=len(d)
open('CryptoTool.ico','wb').write(o+b''.join(D))"

# 3. fat jar
Push-Location build\jar
foreach ($d in @($std, "..\..\libs\gson-2.14.0.jar", "..\..\libs\jackson-databind-3.1.2.jar")) { & "$J\jar.exe" xf (Resolve-Path $d) }
Remove-Item META-INF\*.SF, META-INF\*.RSA, META-INF\*.DSA -ErrorAction SilentlyContinue
Pop-Location
"Main-Class: SimpleUI`n" | Set-Content build\manifest.txt -Encoding ascii
& "$J\jar.exe" cfm build\input\CryptoTool.jar build\manifest.txt -C build\jar .

$common = @('--name','CryptoTool','--input','build\input','--main-jar','CryptoTool.jar','--main-class','SimpleUI',
            '--icon','CryptoTool.ico','--app-version',$Version,
            '--java-options','-Xshare:auto -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Xmx256m')

# 4a. portable app folder
& "$J\jpackage.exe" --type app-image @common --dest dist
if ($LASTEXITCODE) { throw 'jpackage (app-image) failed' }
Write-Host "Done: dist\CryptoTool\CryptoTool.exe"

# 4b. Windows installer (MSI) used by the auto-updater
if ($Installer) {
    $wix = Get-Command candle.exe -ErrorAction SilentlyContinue
    if (-not $wix) { throw 'WiX Toolset 3.x not found. Install it (choco install wixtoolset) and reopen the terminal.' }
    & "$J\jpackage.exe" --type msi @common --dest dist\installer `
        --win-upgrade-uuid $UpgradeUuid --win-per-user-install --win-menu --win-menu-group CryptoTool --win-shortcut `
        --vendor 'CryptoTool' --description 'CryptoTool - AES encrypt / decrypt utility'
    if ($LASTEXITCODE) { throw 'jpackage (msi) failed' }
    Write-Host "Done: dist\installer\CryptoTool-$Version.msi"
}
