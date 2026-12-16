# One line describing the Windows power setting, for environment.txt (Stage 2 hypothesis H4:
# "low-load tail latency depends on the laptop's power management").
# Windows 11 "Power mode" (Best performance / Balanced / Best power efficiency) is a power-scheme
# overlay; the scheme itself stays "Balanced". Prints: plan=...; mode=...; ac_power=...
$ErrorActionPreference = 'SilentlyContinue'
$plan = ((powercfg /getactivescheme) -replace '.*\((.*)\).*', '$1')
$key = 'HKLM:\SYSTEM\CurrentControlSet\Control\Power\User\PowerSchemes'
$overlay = (Get-ItemProperty $key).ActiveOverlayAcPowerScheme
$names = @{
  'ded574b5-45a0-4f42-8737-46345c09c238' = 'Best performance'
  '3af9b8d9-7c97-431d-ad78-34a8bfea439f' = 'Better performance'
  '961cc777-2547-4f9d-8174-7d86181b8a7a' = 'Best power efficiency'
  '00000000-0000-0000-0000-000000000000' = 'Balanced (recommended)'
}
$mode = if ($overlay) { $names[$overlay.ToString().ToLower()] } else { $null }
if (-not $mode) { $mode = "unknown ($overlay)" }
$battery = Get-CimInstance Win32_Battery
# BatteryStatus: 1 discharging, 4 low, 5 critical (all on battery); 2, 3, 6-9, 11 are on AC power.
$ac = if ($battery) { if ($battery.BatteryStatus -in 1, 4, 5) { "on battery ($($battery.EstimatedChargeRemaining)%)" } else { 'plugged in' } } else { 'no battery' }
"plan=$plan; mode_when_plugged_in=$mode; power_source=$ac"
