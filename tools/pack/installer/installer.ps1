$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$id = '%PROFILE%'
$mc = Join-Path $env:APPDATA '.minecraft'
$game = Join-Path $env:APPDATA '.9lbpack'
$utf8 = New-Object System.Text.UTF8Encoding($false)
function Read-Block($name) {
  $a = $all.IndexOf("`n#$name`r`n")
  $b = if ($a -ge 0) { $all.IndexOf("`r`n#END", $a) } else { -1 }
  if ($b -lt 0) { throw 'This file is damaged. Download it again.' }
  $a += $name.Length + 4
  , [Convert]::FromBase64String($all.Substring($a, $b - $a))
}
function Read-Json($name) { [Text.Encoding]::UTF8.GetString((Read-Block $name)) | ConvertFrom-Json }
function Get-Sum($file) {
  $sha = [Security.Cryptography.SHA512]::Create(); $in = [IO.File]::OpenRead($file)
  try { [BitConverter]::ToString($sha.ComputeHash($in)).Replace('-', '').ToLower() } finally { $in.Dispose(); $sha.Dispose() }
}
function Get-LauncherFiles { @('launcher_profiles.json', 'launcher_profiles_microsoft_store.json' | ForEach-Object { Join-Path $mc $_ } | Where-Object { Test-Path -LiteralPath $_ }) }
try {
  Write-Host ''
  Write-Host '  9LB PaCK by L4oa' -ForegroundColor Yellow
  Write-Host '  for Minecraft Java %MINECRAFT%'
  Write-Host ''
  if ((Get-LauncherFiles).Count -eq 0) { throw 'Minecraft Java was not found. Open the Minecraft Launcher once, close it, then run this again.' }
  while (Get-Process -Name 'MinecraftLauncher', 'Minecraft' -ErrorAction SilentlyContinue) {
    Write-Host '  Please close the Minecraft Launcher, then press Enter.'
    if ([Console]::IsInputRedirected) { throw 'The Minecraft Launcher is open.' }
    [void](Read-Host)
  }

  # The pack has a game folder of its own, so the player's worlds and mods stay as they are.
  $mods = Join-Path $game 'mods'
  [void][IO.Directory]::CreateDirectory($mods)
  $list = @(Read-Json 'LIST' | ForEach-Object { $_ })
  [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
  $n = 0
  foreach ($mod in $list) {
    $n++
    $to = Join-Path $mods $mod.name
    if ((Test-Path -LiteralPath $to) -and (Get-Sum $to) -eq $mod.sha512) { continue }
    Write-Host "  Getting mod $n of $($list.Count): $($mod.name)"
    $part = "$to.part"
    for ($try = 1; ; $try++) {
      try {
        $web = New-Object Net.WebClient
        $web.Headers.Add('User-Agent', 'modpack-installer')
        try { $web.DownloadFile($mod.url, $part) } finally { $web.Dispose() }
        if ((Get-Sum $part) -ne $mod.sha512) { throw 'arrived damaged' }
        break
      } catch {
        if ($try -ge 3) { throw "Could not get $($mod.name). Is the internet working? Run this again, it goes on where it stopped." }
        Start-Sleep -Seconds 2
      }
    }
    try { [IO.File]::Copy($part, $to, $true) } catch { throw 'Minecraft is still open. Close it and run this again.' }
    [IO.File]::Delete($part)
  }
  foreach ($own in 'season', 'groovebox') {
    try { [IO.File]::WriteAllBytes((Join-Path $mods "$own.jar"), (Read-Block $own.ToUpper())) } catch [IO.IOException] { throw 'Minecraft is still open. Close it and run this again.' }
  }

  # What an older version of this pack brought and the new one does not have goes away. Mods the player added stay.
  $names = @($list | ForEach-Object { $_.name }) + 'season.jar', 'groovebox.jar'
  $note = Join-Path $game '9lb-pack-mods.txt'
  if (Test-Path -LiteralPath $note) {
    foreach ($old in [IO.File]::ReadAllLines($note)) {
      if ($old -and $old -eq [IO.Path]::GetFileName($old) -and $names -notcontains $old) { Remove-Item -LiteralPath (Join-Path $mods $old) -ErrorAction SilentlyContinue }
    }
  }
  [IO.File]::WriteAllLines($note, [string[]]$names, $utf8)

  # Settings to start with, and the world of the friend in the server list. What is there already stays.
  foreach ($file in (Read-Json 'SETTINGS')) {
    $to = Join-Path $game $file.path
    if (Test-Path -LiteralPath $to) { continue }
    try {
      [void][IO.Directory]::CreateDirectory((Split-Path -Parent $to))
      [IO.File]::WriteAllBytes($to, [Convert]::FromBase64String($file.data))
    } catch { }
  }

  # Fabric: the launcher downloads the rest by itself on the first start.
  $version = Join-Path $mc "versions\$id"
  [void][IO.Directory]::CreateDirectory($version)
  [IO.File]::WriteAllBytes((Join-Path $version "$id.json"), (Read-Block 'FABRIC'))

  # The launcher gives the game 2 GB, which is tight for this many mods.
  $ram = 0
  try { $ram = [math]::Round((Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory / 1GB) } catch { }
  $heap = if ($ram -ge 12) { 4 } elseif ($ram -ge 7) { 3 } else { 2 }
  $java = "-Xmx${heap}G -XX:+UnlockExperimentalVMOptions -XX:+UseG1GC -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=32M"
  $icon = 'data:image/png;base64,' + [Convert]::ToBase64String((Read-Block 'ICON'))
  $now = (Get-Date).ToUniversalTime().ToString("yyyy-MM-dd'T'HH:mm:ss.fff'Z'")
  foreach ($file in Get-LauncherFiles) {
    $json = [IO.File]::ReadAllText($file) | ConvertFrom-Json
    if (-not $json.profiles) { $json | Add-Member -Force NoteProperty profiles (New-Object psobject) }
    $entry = [pscustomobject]@{ created = $now; gameDir = $game; icon = $icon; javaArgs = $java; lastUsed = $now; lastVersionId = $id; name = '9LB PaCK'; type = 'custom' }
    $json.profiles | Add-Member -Force NoteProperty '9lbpack' $entry
    $text = $json | ConvertTo-Json -Depth 50
    [void]($text | ConvertFrom-Json)
    [IO.File]::Copy($file, "$file.before-9lbpack", $true)
    [IO.File]::WriteAllText($file, $text, $utf8)
  }
  Write-Host ''
  Write-Host '  Done!' -ForegroundColor Green
  Write-Host '  1. Open the Minecraft Launcher.' -ForegroundColor Green
  Write-Host '  2. Choose "9LB PaCK" next to the Play button and press Play.' -ForegroundColor Green
  Write-Host '  3. Multiplayer, then double-click the world.' -ForegroundColor Green
} catch {
  Write-Host "  Not installed: $($_.Exception.Message)" -ForegroundColor Red
  $failed = $true
}
Write-Host ''
if ($failed) { exit 1 }
