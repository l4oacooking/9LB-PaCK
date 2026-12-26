# Puts a file on the clipboard, ready for Ctrl+V in Discord or WhatsApp. usage: powershell -NoProfile -STA -File clipboard.ps1 <file>
# Set-Clipboard -Path came back empty, so this uses Windows Forms and looks afterwards.
param([Parameter(Mandatory)][string]$File)
Add-Type -AssemblyName System.Windows.Forms
$full = (Resolve-Path -LiteralPath $File).Path
$list = New-Object System.Collections.Specialized.StringCollection
[void]$list.Add($full)
[System.Windows.Forms.Clipboard]::SetFileDropList($list)
Start-Sleep -Milliseconds 500
if (@([System.Windows.Forms.Clipboard]::GetFileDropList()) -contains $full) { "on the clipboard: $full" } else { 'NOT on the clipboard'; exit 1 }
