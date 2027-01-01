$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$id = '%PROFILE%'
$mc = Join-Path $env:APPDATA '.minecraft'
$lunarHome = Join-Path $env:USERPROFILE '.lunarclient'
$utf8 = New-Object System.Text.UTF8Encoding($false)
Add-Type -AssemblyName System.IO.Compression.FileSystem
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
# The name a mod has inside, whatever its file is called.
function Get-ModId($file) {
  try {
    $zip = [IO.Compression.ZipFile]::OpenRead($file)
    try {
      $entry = $zip.GetEntry('fabric.mod.json')
      if (-not $entry) { return '' }
      $reader = New-Object IO.StreamReader($entry.Open())
      try { if ($reader.ReadToEnd() -match '"id"\s*:\s*"([^"]+)"') { $matches[1] } else { '' } } finally { $reader.Dispose() }
    } finally { $zip.Dispose() }
  } catch { '' }
}

# Puts all mods into a folder. Another version of the same mod would clash, so it moves to a folder beside it; nothing is deleted.
function Install-Mods($mods, $list, $aside) {
  [void][IO.Directory]::CreateDirectory($mods)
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
  $names = @($list | ForEach-Object { $_.name }) + 'season.jar', 'groovebox.jar'
  $ids = @($names | ForEach-Object { Get-ModId (Join-Path $mods $_) } | Where-Object { $_ })
  foreach ($file in [IO.Directory]::GetFiles($mods, '*.jar')) {
    $name = [IO.Path]::GetFileName($file)
    if ($names -contains $name -or $ids -notcontains (Get-ModId $file)) { continue }
    [void][IO.Directory]::CreateDirectory($aside)
    $to = Join-Path $aside $name
    try { if (Test-Path -LiteralPath $to) { [IO.File]::Delete($to) }; [IO.File]::Move($file, $to) } catch { throw 'Minecraft is still open. Close it and run this again.' }
    Write-Host "  $name was there in another version. It is now in $aside"
  }
  , $names
}

# All at once with curl, which shows how far it is. An older Windows cannot do that and gets them one after the other.
function Save-Files($folder, $files) {
  $curl = Join-Path $env:SystemRoot 'System32\curl.exe'
  if (Test-Path -LiteralPath $curl) {
    $list = @('-Z', '-f', '-L', '--retry', '3')
    foreach ($n in $files.Keys) { $list += '-o', (Join-Path $folder $n), $files[$n] }
    & $curl @list
    if ($LASTEXITCODE -eq 0) { return }
  }
  foreach ($n in $files.Keys) {
    for ($try = 1; ; $try++) {
      $web = New-Object Net.WebClient
      $web.Headers.Add('User-Agent', 'modpack-installer')
      try { $web.DownloadFile($files[$n], (Join-Path $folder $n)); break } catch { if ($try -ge 3) { throw "could not get $n, is the internet working?" }; Start-Sleep -Seconds 2 } finally { $web.Dispose() }
    }
  }
}
# Compared with the fingerprint its makers publish.
function Test-File($folder, $file, $sums, $line) {
  $text = @([IO.File]::ReadAllLines((Join-Path $folder $sums)) | Where-Object { $_ -match $line }) -join ' '
  $sum = [regex]::Match($text, '[0-9A-Fa-f]{64}').Value
  if (-not $sum) { throw "$file arrived damaged" }
  Test-Sum $folder $file $sum
}
function Test-Sum($folder, $file, $sum) {
  if ((Get-FileHash -Algorithm SHA256 -LiteralPath (Join-Path $folder $file)).Hash -ne $sum) { throw "$file arrived damaged" }
}
function Expand-One($zipFile, $end, $to) {
  $zip = [IO.Compression.ZipFile]::OpenRead($zipFile)
  try {
    $entry = $zip.Entries | Where-Object { $_.FullName.Replace('\', '/') -like "*$end" } | Select-Object -First 1
    if (-not $entry) { throw "$end is missing in the download" }
    [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $to, $true)
  } finally { $zip.Dispose() }
}

# Groovebox gets its songs and films with three programs, from the pages of those who make them. Without them a vinyl says "yt-dlp is missing". The game does not see copies installed elsewhere.
function Install-Music($games) {
  $games = @($games | Where-Object { $bin = Join-Path $_ 'groovebox\bin'; @('yt-dlp', 'ffmpeg' | Where-Object { -not (Test-Path -LiteralPath (Join-Path $bin "$_.exe")) }).Count -or -not (Test-Path (Join-Path $bin '*') -Include 'deno.exe', 'node.exe') })
  if (-not $games.Count) { Write-Host '  The programs for music are there already.'; return }
  $tar = Join-Path $env:SystemRoot 'System32\tar.exe'
  $tmp = Join-Path $env:TEMP ('9lb-music-' + [guid]::NewGuid().ToString('N'))
  $yt = 'https://github.com/yt-dlp/yt-dlp/releases/latest/download'
  $deno = 'https://github.com/denoland/deno/releases/latest/download/deno-x86_64-pc-windows-msvc.zip'
  # From its maker's page on GitHub: the maker's own site gave 0.2 MB a second (2026-12-30), and a friend waited more than ten minutes. One fixed version, so its fingerprints are written here.
  $ff = 'https://github.com/GyanD/codexffmpeg/releases/download/9.1/ffmpeg-9.1-essentials_build'
  $sum7z = '835b9a733445ba7a56a37a26cf7bde84e2f3ce7da2a8ec984276bb2abb1b922c'
  $sumZip = 'b9bbbb3acece000cbeec994f856649354e52c773807841e78908374b24d658fd'
  # Windows 10 often cannot open a .7z. The same program as a .zip is larger, but every Windows can.
  $can7z = $false
  if (-not $env:PACK_NO_7Z -and (Test-Path -LiteralPath $tar)) { try { $can7z = [bool]((& $tar --version) -match 'liblzma') } catch { } }
  try {
    [void][IO.Directory]::CreateDirectory($tmp)
    Write-Host "  Getting the programs for music: yt-dlp, FFmpeg and Deno, about $(if ($can7z) { 105 } else { 190 }) MB."
    Write-Host '  This can take a few minutes, please leave this window open...'
    $get = [ordered]@{ 'yt-dlp.exe' = "$yt/yt-dlp.exe"; 'yt.txt' = "$yt/SHA2-256SUMS"; 'deno.zip' = $deno; 'deno.txt' = "$deno.sha256sum" }
    if ($can7z) { $get['ffmpeg.7z'] = "$ff.7z" } else { $get['ffmpeg.zip'] = "$ff.zip" }
    Save-Files $tmp $get
    Test-File $tmp 'yt-dlp.exe' 'yt.txt' '\syt-dlp\.exe$'
    Test-File $tmp 'deno.zip' 'deno.txt' '[0-9A-Fa-f]{64}'
    Expand-One (Join-Path $tmp 'deno.zip') 'deno.exe' (Join-Path $tmp 'deno.exe')
    $film = Join-Path $tmp 'ffmpeg.exe'
    if ($can7z) {
      Test-Sum $tmp 'ffmpeg.7z' $sum7z
      try { & $tar -xf (Join-Path $tmp 'ffmpeg.7z') -C $tmp --strip-components 2 '*/bin/ffmpeg.exe' 2>$null } catch { }
    }
    if (-not (Test-Path -LiteralPath $film) -or (Get-Item -LiteralPath $film).Length -eq 0) {
      if ($can7z) {
        Write-Host '  Getting FFmpeg in another form, about 120 MB more...'
        Save-Files $tmp ([ordered]@{ 'ffmpeg.zip' = "$ff.zip" })
      }
      Test-Sum $tmp 'ffmpeg.zip' $sumZip
      Expand-One (Join-Path $tmp 'ffmpeg.zip') '/bin/ffmpeg.exe' $film
    }
    foreach ($game in $games) {
      $bin = Join-Path $game 'groovebox\bin'
      [void][IO.Directory]::CreateDirectory($bin)
      foreach ($f in 'yt-dlp.exe', 'ffmpeg.exe', 'deno.exe') { [IO.File]::Copy((Join-Path $tmp $f), (Join-Path $bin $f), $true) }
    }
    Write-Host '  The programs for music are in.' -ForegroundColor Green
  } catch {
    Write-Host "  The pack is in, but music will not play yet: $($_.Exception.Message)" -ForegroundColor Yellow
    Write-Host '  Close Minecraft and run this file again, it only gets what is missing.' -ForegroundColor Yellow
  } finally { Remove-Item -LiteralPath $tmp -Recurse -Force -ErrorAction SilentlyContinue }
}

function Install-Lunar {
  Write-Host '  For Lunar Client.'
  Write-Host ''
  $list = @(Read-Json 'LIST' | ForEach-Object { $_ } | Where-Object { $_.lunar })
  $profiles = Join-Path $lunarHome 'profiles'
  # The pack was put into Lunar before, perhaps without our two mods: it is completed there. Otherwise the folder for Fabric %MINECRAFT% that every Lunar has.
  $packs = @()
  if (Test-Path -LiteralPath $profiles) { $packs = @([IO.Directory]::GetDirectories($profiles) | Where-Object { [IO.Path]::GetFileName($_) -like '9lb-pack*' }) }
  $aside = Join-Path $lunarHome '9lb-pack-moved-mods'
  if ($packs.Count) {
    foreach ($pack in $packs) { [void](Install-Mods (Join-Path $pack 'mods') $list $aside) }
    Install-Music $packs
    Write-Done 'Open Lunar and go to Versions, then Modpacks.' 'Start "9LB PaCK by L4oa".'
  } else {
    [void](Install-Mods (Join-Path $profiles '1.21\mods\fabric-%MINECRAFT%') $list $aside)
    # Without a pack of its own, Lunar plays in Minecraft's normal folder.
    Install-Music @($mc)
    Write-Done 'Open Lunar and choose version %MINECRAFT%.' 'Set the addon to Fabric and press Launch.'
  }
}

function Install-Normal {
  Write-Host '  For the normal Minecraft Launcher.'
  Write-Host ''
  if ((Get-LauncherFiles).Count -eq 0) { throw 'Minecraft Java was not found. Open the Minecraft Launcher once, close it, then run this again.' }
  while (Get-Process -Name 'MinecraftLauncher', 'Minecraft' -ErrorAction SilentlyContinue) {
    Write-Host '  Please close the Minecraft Launcher, then press Enter.'
    if ([Console]::IsInputRedirected) { throw 'The Minecraft Launcher is open.' }
    [void](Read-Host)
  }

  # The pack has a game folder of its own, so the player's worlds and mods stay as they are.
  $game = Join-Path $env:APPDATA '.9lbpack'
  $mods = Join-Path $game 'mods'
  $names = Install-Mods $mods @(Read-Json 'LIST' | ForEach-Object { $_ }) (Join-Path $game 'moved mods')

  # What an older version of this pack brought and the new one does not have goes away. Mods the player added stay.
  $note = Join-Path $game '9lb-pack-mods.txt'
  if (Test-Path -LiteralPath $note) {
    foreach ($old in [IO.File]::ReadAllLines($note)) {
      if ($old -and $old -eq [IO.Path]::GetFileName($old) -and $names -notcontains $old) { Remove-Item -LiteralPath (Join-Path $mods $old) -ErrorAction SilentlyContinue }
    }
  }
  [IO.File]::WriteAllLines($note, [string[]]$names, $utf8)

  # Settings to start with. What is there already stays.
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
  Install-Music @($game)
  Write-Done 'Open the Minecraft Launcher.' 'Choose "9LB PaCK" next to the Play button and press Play.'
}

function Write-Done($first, $second) {
  Write-Host ''
  Write-Host '  Done!' -ForegroundColor Green
  Write-Host "  1. $first" -ForegroundColor Green
  Write-Host "  2. $second" -ForegroundColor Green
  Write-Host '  3. Join your friend and press U: your phone opens.' -ForegroundColor Green
  Write-Host ''
  Write-Host '  From now on the pack updates itself. You do not need this file again.' -ForegroundColor Green
}

try {
  Write-Host ''
  Write-Host '  9LB PaCK by L4oa' -ForegroundColor Yellow
  Write-Host '  for Minecraft Java %MINECRAFT%, with Groovebox'
  Write-Host ''
  [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
  $hasLunar = Test-Path -LiteralPath $lunarHome
  $hasNormal = (Get-LauncherFiles).Count -gt 0
  $choice = $env:PACK_FOR
  if (-not $choice -and $hasLunar -and $hasNormal) {
    Write-Host '  What do you play with?'
    Write-Host '  1 = Lunar Client'
    Write-Host '  2 = the normal Minecraft Launcher'
    do { $choice = (Read-Host '  Type 1 or 2 and press Enter').Trim() } until ($choice -in '1', '2')
    Write-Host ''
  } elseif (-not $choice) {
    if (-not $hasLunar -and -not $hasNormal) { throw 'Neither Lunar nor Minecraft Java was found. Open one of them once, close it, then run this again.' }
    $choice = if ($hasLunar) { '1' } else { '2' }
  }
  if ($choice -eq '1') { Install-Lunar } else { Install-Normal }
} catch {
  Write-Host "  Not installed: $($_.Exception.Message)" -ForegroundColor Red
  $failed = $true
}
Write-Host ''
if ($failed) { exit 1 }
