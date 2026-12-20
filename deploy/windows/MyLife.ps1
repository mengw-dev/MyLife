param(
    [ValidateSet('Start','Choose','Stop')] [string]$Action = 'Start',
    [ValidateSet('Auto','Docker','Portable')] [string]$Mode = 'Auto',
    [switch]$NoBrowser,
    [string]$StateDirectory = (Join-Path $env:LOCALAPPDATA 'MyLife\QuickStart')
)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$root = (Get-Item -LiteralPath "$PSScriptRoot\..\..").FullName
# 验收只替换 MyLife 自己的数据路径，Docker Desktop 等子进程使用正常的系统目录。
$state = [IO.Path]::GetFullPath($StateDirectory)
[void][IO.Directory]::CreateDirectory($state)
$bundled = Test-Path -LiteralPath "$root\app\mylife.jar"
$choiceFile = "$state\mode.txt"

function New-LocalPassword {
    $bytes = New-Object byte[] 24
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [BitConverter]::ToString($bytes).Replace('-', '')
}

function Find-LocalPort([int]$Preferred) {
    foreach ($port in @($Preferred, 0)) {
        $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $port)
        $listener.ExclusiveAddressUse = $true
        try {
            $listener.Start()
            return $listener.LocalEndpoint.Port
        } catch [Net.Sockets.SocketException] {
            Write-Host "端口 $port 正忙，正在选择其他端口。"
        } finally { $listener.Stop() }
    }
    throw '未找到可用的本机端口。'
}

function Wait-MyLife([int]$Port, [scriptblock]$CheckProcess) {
    $url = "http://127.0.0.1:$Port"
    $deadline = (Get-Date).AddMinutes(5)
    Write-Host '正在等待 MyLife 和「大学四年」示例年鉴就绪…'
    do {
        & $CheckProcess
        try {
            $health = Invoke-RestMethod "$url/actuator/health" -TimeoutSec 4
            $trial = Invoke-RestMethod "$url/api/v1/trial/templates" -TimeoutSec 5
            if ($health.status -eq 'UP' -and $trial.data.templates.key -contains 'college-life') {
                $page = Invoke-WebRequest "$url/login" -UseBasicParsing -TimeoutSec 5
                if ($page.Content -match 'id="app"') { return "$url/login" }
            }
        } catch { $lastError = $_.Exception.Message }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    throw "等待服务就绪超时。$lastError"
}

function Select-LaunchMode {
    $installed = Get-Command docker.exe -ErrorAction SilentlyContinue
    if ($Action -ne 'Choose') {
        if (Test-Path -LiteralPath $choiceFile) {
            $saved = [IO.File]::ReadAllText($choiceFile).Trim()
            if ($saved -eq 'Portable' -or ($saved -eq 'Docker' -and $installed)) { return $saved }
        }
        if ($installed) { return 'Docker' }
    }
    if ($installed) {
        Write-Host '[1] 使用 Docker 启动当前源码'
    } else {
        Write-Host '当前电脑尚未安装 Docker。'
        Write-Host '[1] 安装 Docker 并启动'
    }
    Write-Host '[2] 使用 Windows 免安装版（已发布版本，不包含本地源码改动）'
    Write-Host '[0] 退出'
    while ($true) {
        switch (Read-Host '请选择启动方式') {
            '1' { return 'Docker' }
            '2' { return 'Portable' }
            '0' { return }
        }
    }
}

. "$PSScriptRoot\Portable.ps1"
if (!$bundled) { . "$PSScriptRoot\Docker.ps1" }

try {
    $lock = [IO.File]::Open("$state\launcher.lock", 'OpenOrCreate', 'ReadWrite', 'None')
    if ($bundled) { $Mode = 'Portable' }
    if ($Action -eq 'Stop') {
        if ($Mode -ne 'Docker') { Stop-Portable }
        if ($Mode -ne 'Portable') { Stop-LocalDocker }
        Write-Host 'MyLife 已停止，数据库和照片已保留。'
        exit 0
    }
    if ($Mode -eq 'Auto') {
        $selection = Select-LaunchMode
        if (!$selection) { exit 0 }
        $Mode = $selection
    }
    if ($Mode -eq 'Docker') {
        $address = Start-LocalDocker
    } else {
        $address = Start-Portable
    }
    if (!$bundled) { [IO.File]::WriteAllText($choiceFile, $Mode) }
    Write-Host "MyLife 已就绪  $address" -ForegroundColor Green
    $env:QUICK_DB_PASSWORD = $null
    $env:QUICK_ROOT_PASSWORD = $null
    if (!$NoBrowser) { Start-Process $address }
} catch {
    if (!$lock) {
        Write-Host "无法锁定 $state，请检查目录权限或等待另一个启动任务结束。" -ForegroundColor Red
    } else {
        Write-Host $_.Exception.Message -ForegroundColor Red
        if (!$bundled) { Write-Host '也可以双击「选择启动方式.bat」切换方式。' }
    }
    exit 1
} finally {
    if ($lock) { $lock.Dispose() }
}
