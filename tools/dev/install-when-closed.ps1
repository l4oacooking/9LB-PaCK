# Waits until Minecraft in Lunar is closed, puts the new jar into its mods folder and compares both files. Run it in the background.
# usage: powershell -NoProfile -File install-when-closed.ps1 -Jar <new jar> -Mods <mods folder> [-Id <mod id>]
param([Parameter(Mandatory)][string]$Jar, [Parameter(Mandatory)][string]$Mods, [string]$Id)
$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $Jar)) { "NOT installed: $Jar is missing"; exit 1 }
if (-not (Test-Path -LiteralPath $Mods)) { "NOT installed: $Mods is missing"; exit 1 }
while (Get-CimInstance Win32_Process -Filter "Name='javaw.exe'" | Where-Object { $_.CommandLine -match 'lunar' }) { Start-Sleep -Seconds 3 }
Start-Sleep -Seconds 2
$to = Join-Path $Mods (Split-Path $Jar -Leaf)
for ($i = 0; $i -lt 20; $i++) { try { Copy-Item -LiteralPath $Jar -Destination $to -Force; break } catch { Start-Sleep 1 } }
if (-not (Test-Path -LiteralPath $to) -or (Get-FileHash -LiteralPath $Jar).Hash -ne (Get-FileHash -LiteralPath $to).Hash) { 'NOT installed'; exit 1 }
'installed ' + (Get-FileHash -LiteralPath $to).Hash.Substring(0, 12).ToLower() + ' as ' + $to
# With two files of one mod it is unclear which one the game takes. Only told, never deleted.
if ($Id) { Get-ChildItem -LiteralPath $Mods -Filter "$Id*.jar" | Where-Object { $_.FullName -ne $to } | ForEach-Object { "ANOTHER FILE of this mod is there too: $($_.Name)" } }
