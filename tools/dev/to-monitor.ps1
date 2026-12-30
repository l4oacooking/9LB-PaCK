# Puts the windows of test games onto one monitor, so whoever sits at this PC can watch them there and keeps the main screen for themselves.
# usage: to-monitor.ps1 <part of the monitor's name> [-While <process id>]   runs until that process ends, without one until it is stopped
# Only games started for tests (Fabric Loom or this project's .check folder), never the player's own. It asks until the window is there (a loading game does not answer) and 8 seconds longer; after that it stays wherever somebody drags it.
param([Parameter(Mandatory)][string]$Name, [int]$While = 0)
Add-Type -ReferencedAssemblies System.Windows.Forms, System.Drawing @'
using System; using System.Collections.Generic; using System.Drawing; using System.Runtime.InteropServices; using System.Text; using System.Windows.Forms;
public static class Mover {
	delegate bool Each(IntPtr w, IntPtr l);
	[StructLayout(LayoutKind.Sequential)] struct Box { public int L, T, R, B; }
	[StructLayout(LayoutKind.Sequential, CharSet = CharSet.Ansi)] struct Device { public int cb; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string Name; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Text; public int Flags; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Id; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Key; }
	[DllImport("user32.dll")] static extern bool EnumWindows(Each e, IntPtr l);
	[DllImport("user32.dll")] static extern int GetClassName(IntPtr w, StringBuilder s, int n);
	[DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr w, out int p);
	[DllImport("user32.dll")] static extern bool GetWindowRect(IntPtr w, out Box b);
	[DllImport("user32.dll")] static extern bool SetWindowPos(IntPtr w, IntPtr after, int x, int y, int cx, int cy, uint how);
	[DllImport("user32.dll")] static extern bool EnumDisplayDevices(string of, uint i, ref Device d, uint how);
	[DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
	/// The work area of the monitor whose id holds this, empty if it is off.
	public static Rectangle Area(string id) {
		foreach (Screen s in Screen.AllScreens) { Device d = new Device(); d.cb = Marshal.SizeOf(d); if (EnumDisplayDevices(s.DeviceName, 0, ref d, 1) && d.Id.ToUpper().Contains(id.ToUpper())) return s.WorkingArea; }
		return Rectangle.Empty;
	}
	/// Windows of games as "window process", also those not shown yet.
	public static List<long[]> Games() {
		List<long[]> all = new List<long[]>();
		EnumWindows((w, l) => { StringBuilder s = new StringBuilder(32); GetClassName(w, s, 32); if (s.ToString() == "GLFW30") { int p; GetWindowThreadProcessId(w, out p); all.Add(new long[] { w.ToInt64(), p }); } return true; }, IntPtr.Zero);
		return all;
	}
	/// Into the middle of the area, smaller if it does not fit. Takes no focus and does not wait for the game, which answers nothing while it loads (0x4000). False if it was there already.
	public static bool Put(long window, Rectangle a) {
		IntPtr w = new IntPtr(window); Box b; if (!GetWindowRect(w, out b)) return false;
		int cx = b.R - b.L, cy = b.B - b.T, x = b.L + cx / 2, y = b.T + cy / 2;
		if (a.Contains(x, y)) return false;
		cx = Math.Min(cx, a.Width); cy = Math.Min(cy, a.Height);
		return SetWindowPos(w, IntPtr.Zero, a.X + (a.Width - cx) / 2, a.Y + (a.Height - cy) / 2, cx, cy, 0x4014);
	}
}
'@
[void][Mover]::SetProcessDPIAware()
$monitor = Get-CimInstance -Namespace root\wmi -ClassName WmiMonitorID | Where-Object { (-join ($_.UserFriendlyName | Where-Object { $_ } | ForEach-Object { [char]$_ })) -like "*$Name*" } | Select-Object -First 1
if (-not $monitor) { "No monitor called $Name is on; the windows stay where they are"; exit 3 }
$id = ($monitor.InstanceName -replace '_\d+$', '') -replace '\\', '#'
$until = @{}; $told = @{}
while (-not $While -or (Get-Process -Id $While -ErrorAction SilentlyContinue)) {
	foreach ($g in [Mover]::Games()) {
		$w = $g[0]
		if (-not $until.ContainsKey($w)) {
			$line = (Get-CimInstance Win32_Process -Filter "ProcessId=$($g[1])").CommandLine
			# A big pack can load for minutes before its window answers.
			$until[$w] = if ($line -match 'fabric-loom|devlaunchinjector|minecraft-season[\\/]\.check') { (Get-Date).AddMinutes(4) } else { [datetime]::MinValue }
		}
		if ((Get-Date) -lt $until[$w]) {
			$area = [Mover]::Area($id)
			if ($area.IsEmpty) { continue }
			if (-not [Mover]::Put($w, $area) -and -not $told.ContainsKey($w)) { $told[$w] = 1; $until[$w] = (Get-Date).AddSeconds(8); "$(Get-Date -Format HH:mm:ss) the window of game $($g[1]) is on $Name" }
		}
	}
	Start-Sleep -Milliseconds 250
}
