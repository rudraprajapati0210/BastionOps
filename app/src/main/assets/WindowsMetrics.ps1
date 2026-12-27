param([switch]$Publish, [string]$OpenId)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$cache = Join-Path $env:LOCALAPPDATA 'BastionOps-sensors.json'

function Read-Sensors {
    foreach ($name in 'Global\MAHMSharedMemory','MAHMSharedMemory') {
        $map = $view = $null
        try {
            $map = [IO.MemoryMappedFiles.MemoryMappedFile]::OpenExisting($name, 'Read')
            $view = $map.CreateViewAccessor(0, 0, 'Read')
            if ($view.ReadUInt32(0) -ne 0x4D41484D) { continue }
            $start = $view.ReadUInt32(8)
            $count = $view.ReadUInt32(12)
            $stride = $view.ReadUInt32(16)
            if ($start -lt 24 -or $count -gt 1024 -or $stride -lt 1304 -or
                $start + $stride * $count -gt $view.Capacity) { continue }
            $buf = [byte[]]::new(520)
            for ($i = 0; $i -lt $count; $i++) {
                $offset = $start + $i * $stride
                $value = $view.ReadSingle($offset + 1300)
                if ([float]::IsNaN($value) -or [Math]::Abs($value) -gt 1e30) { continue }
                $null = $view.ReadArray($offset, $buf, 0, 520)
                $label = [Text.Encoding]::Default.GetString($buf,0,260).Split([char]0)[0]
                $unit = [Text.Encoding]::Default.GetString($buf,260,260).Split([char]0)[0]
                [pscustomobject]@{name=$label; unit=$unit; value=$value}
            }
            return
        } catch { continue }
        finally {
            if ($view) { $view.Dispose() }
            if ($map) { $map.Dispose() }
        }
    }
}

# Desktop-only lookup. The SSH client can select an existing random ID only.
function Get-Taskbar {
    $a = [System.Windows.Automation.AutomationElement]
    $tray = $a::RootElement.FindFirst('Children',
        [System.Windows.Automation.PropertyCondition]::new($a::ClassNameProperty,'Shell_TrayWnd'))
    if (!$tray) { return }
    $buttons = $tray.FindAll('Descendants',
        [System.Windows.Automation.PropertyCondition]::new($a::ClassNameProperty,'Taskbar.TaskListButtonAutomationPeer'))
    foreach ($button in $buttons) {
        try {
            $key = $button.Current.AutomationId
            if (!$key.StartsWith('Appid:')) { continue }
            $item = $folder.ParseName($key.Substring(6).Trim())
            if (!$item) { continue }
            if (!$ids.ContainsKey($key)) { $ids[$key] = [guid]::NewGuid().ToString('N') }
            $id = $ids[$key]
            $allowed[$id] = $item
            [pscustomobject]@{id=$id; name=$item.Name}
        } catch { continue }
    }
}

if ($Publish) {
    Add-Type -AssemblyName UIAutomationClient
    Add-Type -AssemblyName UIAutomationTypes
    $folder = (New-Object -ComObject Shell.Application).Namespace('shell:AppsFolder')
    $ids = @{}
    try {
        while ($true) {
            $allowed = @{}
            $apps = @(Get-Taskbar)
            $data = @{sensors=@(Read-Sensors); apps=$apps}
            ConvertTo-Json -InputObject $data -Depth 4 -Compress | Set-Content "$cache.tmp" -Encoding UTF8
            Move-Item -LiteralPath "$cache.tmp" -Destination $cache -Force
            if (Test-Path -LiteralPath "$cache.request") {
                $request = Get-Content -LiteralPath "$cache.request" -Raw
                Remove-Item -LiteralPath "$cache.request"
                if ($request -cmatch '^([0-9a-f]{32}):([0-9a-f]{32}):([0-9]{18})$') {
                    $app = $allowed[$Matches[1]]
                    $nonce = $Matches[2]
                    $age = [DateTime]::UtcNow.Ticks - [long]$Matches[3]
                    if ($app -and $age -ge 0 -and $age -lt 50000000) {
                        try {
                            $app.InvokeVerb('open')
                            Set-Content -LiteralPath "$cache.reply" -Value $nonce -NoNewline
                        } catch {}
                    }
                }
            }
            Start-Sleep -Milliseconds 900
        }
    } finally { Remove-Item -LiteralPath $cache -ErrorAction SilentlyContinue }
}

$desktop = $null
try {
    $file = Get-Item -LiteralPath $cache
    $age = ((Get-Date) - $file.LastWriteTime).TotalSeconds
    if ($file.Length -lt 1MB -and $age -ge 0 -and $age -lt 5) {
        $desktop = Get-Content -LiteralPath $cache -Raw | ConvertFrom-Json
    }
} catch {}
if ($OpenId) {
    if ($OpenId -cnotmatch '^[0-9a-f]{32}$' -or $OpenId -cnotin $desktop.apps.id) { throw 'App unavailable' }
    $nonce = [guid]::NewGuid().ToString('N')
    $request = $OpenId + ':' + $nonce + ':' + [DateTime]::UtcNow.Ticks
    Set-Content -LiteralPath "$cache.new" -Value $request -NoNewline
    Move-Item -LiteralPath "$cache.new" -Destination "$cache.request" -Force
    for ($i=0; $i -lt 50; $i++) {
        Start-Sleep -Milliseconds 100
        if ((Get-Content -LiteralPath "$cache.reply" -Raw -ErrorAction SilentlyContinue) -ceq $nonce) {
            'OK'
            return
        }
    }
    throw 'No desktop acknowledgement'
}

$os = Get-CimInstance Win32_OperatingSystem
$cpu = Get-CimInstance Win32_Processor | Select-Object -First 1
$sensors = @(Read-Sensors)
if (!$sensors.Count -and $desktop) { $sensors = @($desktop.sensors) }
$disks = @(Get-CimInstance Win32_LogicalDisk -Filter 'DriveType=3' |
    Select-Object DeviceID,Size,FreeSpace)
$net = @(Get-NetAdapterStatistics -ErrorAction SilentlyContinue |
    Select-Object Name,ReceivedBytes,SentBytes)
$processes = @(Get-CimInstance Win32_PerfFormattedData_PerfProc_Process -ErrorAction SilentlyContinue |
    Where-Object IDProcess | Select-Object IDProcess,Name,PercentProcessorTime,WorkingSetPrivate)
@{
    apps=@($desktop.apps | Where-Object { $_ }); desktop=($null -ne $desktop)
    hostname=$env:COMPUTERNAME; os=$os.Caption; uptime=[long]((Get-Date)-$os.LastBootUpTime).TotalSeconds
    total=$os.TotalVisibleMemorySize * 1024; free=$os.FreePhysicalMemory * 1024
    model=$cpu.Name; threads=$os.NumberOfLogicalProcessors; cpu=$cpu.LoadPercentage
    disks=$disks; net=$net; processes=$processes; sensors=$sensors
} | ConvertTo-Json -Depth 4 -Compress
