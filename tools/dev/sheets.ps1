# Puts pictures onto overview sheets, 3 x 3 on each. usage: powershell -File sheets.ps1 <folder with png> <out folder> [from number] [to number]
param([string]$in, [string]$out, [int]$from = 0, [int]$to = 9999)
Add-Type -AssemblyName System.Drawing
New-Item -ItemType Directory -Force -Path $out | Out-Null
$all = @(Get-ChildItem $in -Filter *.png | Where-Object { $_.Name -match '^(\d+)_' -and [int]$Matches[1] -ge $from -and [int]$Matches[1] -le $to } | Sort-Object Name)
$w = 620; $h = 349; $label = 18; $font = New-Object System.Drawing.Font 'Segoe UI', 10
for ($s = 0; $s * 9 -lt $all.Count; $s++) {
	$sheet = New-Object System.Drawing.Bitmap ($w * 3), (($h + $label) * 3)
	$g = [System.Drawing.Graphics]::FromImage($sheet); $g.Clear([System.Drawing.Color]::Black)
	$g.InterpolationMode = 'HighQualityBicubic'
	for ($i = 0; $i -lt 9 -and $s * 9 + $i -lt $all.Count; $i++) {
		$f = $all[$s * 9 + $i]; $x = ($i % 3) * $w; $y = [math]::Floor($i / 3) * ($h + $label)
		$p = [System.Drawing.Image]::FromFile($f.FullName)
		$g.DrawImage($p, $x, $y + $label, $w - 4, $h - 2); $p.Dispose()
		$g.DrawString($f.BaseName, $font, [System.Drawing.Brushes]::Yellow, $x + 2, $y)
	}
	$g.Dispose(); $name = Join-Path $out ('sheet_{0:00}.png' -f $s); $sheet.Save($name); $sheet.Dispose(); $name
}
