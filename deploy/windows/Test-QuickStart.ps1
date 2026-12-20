# 用 PowerShell 7 验收实际 ZIP。启动器本身由 Windows 自带的 PowerShell 5.1 运行。
[CmdletBinding(DefaultParameterSetName='Archive')]
param(
    [Parameter(ParameterSetName='Archive', Mandatory)][string]$Archive,
    [Parameter(ParameterSetName='Service', Mandatory)][int]$Port
)
$ErrorActionPreference = 'Stop'

function Test-LocalYearbook([int]$WebPort) {
    $url = "http://127.0.0.1:$WebPort"
    $page = Invoke-WebRequest "$url/timeline/year/2025"
    if ($page.Content -notmatch 'src="(/assets/[^"]+\.js)"') { throw '前端路由未返回构建页' }
    $script = Invoke-WebRequest "$url$($Matches[1])"
    if ($script.Headers.'Content-Type' -notmatch 'javascript') { throw '缺少 JavaScript 静态资源' }
    $anon = Invoke-WebRequest "$url/api/v1/auth/me" -SkipHttpErrorCheck
    if ($anon.StatusCode -ne 401) { throw '未登录时受保护的接口必须返回 401' }
    $token = Invoke-RestMethod "$url/api/v1/auth/csrf" -SessionVariable session
    $trial = Invoke-RestMethod "$url/api/v1/trial/session" -Method Post -WebSession $session -ContentType 'application/json' -Headers @{
        'X-XSRF-TOKEN' = $token.data.token
    } -Body '{"templateKey":"college-life"}'
    if (!$trial.data.trial) { throw '体验登录失败' }
    $years = Invoke-RestMethod "$url/api/v1/timeline/years" -WebSession $session
    if ($years.code -ne 0 -or !$years.data) { throw '未读取到体验年鉴' }
    Write-Host "已验证前端路由、静态资源、匿名拦截、体验登录和时间线，端口 $WebPort"
}

if ($PSCmdlet.ParameterSetName -eq 'Service') { Test-LocalYearbook $Port; return }

$Archive = (Resolve-Path -LiteralPath $Archive).Path

$sandbox = Join-Path $env:TEMP "MyLife-$([guid]::NewGuid().ToString('N').Substring(0,8))"

$state = "$sandbox\中文 测试\MyLife\QuickStart"
$package = "$state\package"
$launcher = "$package\deploy\windows\MyLife.ps1"
$started = $false
try {
    . "$PSScriptRoot\Release.ps1"
    $digest = 'sha256:' + ((Get-Content -LiteralPath "$Archive.sha256") -split ' ')[0]
    try {
        Install-PortableArchive $Archive ('sha256:' + '0' * 64) $package
        throw '未拒绝错误的校验值'
    } catch { if ($_.Exception.Message -notmatch '校验失败') { throw } }
    Install-PortableArchive $Archive $digest $package
    foreach ($file in '启动MyLife.bat','停止MyLife.bat','使用说明.txt','mysql\LICENSE','java\NOTICE') {
        if (!(Test-Path -LiteralPath "$package\$file")) { throw "缺少 $file" }
    }
    foreach ($attempt in 1,2) {
        $started = $true
        powershell.exe -NoProfile -ExecutionPolicy Bypass -File $launcher -StateDirectory $state -NoBrowser
        if ($LASTEXITCODE) {
            Get-Content -LiteralPath "$state\portable\mysql.log" -Tail 40 -ErrorAction SilentlyContinue |
                Where-Object { $_ -match '\[ERROR\]' } |
                ForEach-Object { Write-Host ($_ -replace '(?i)[0-9a-f]{48}', '[redacted]') }
            Get-Content -LiteralPath "$state\portable\app.log" -Tail 100 -ErrorAction SilentlyContinue |
                Where-Object { $_ -match 'Caused by:| ERROR ' } |
                ForEach-Object { Write-Host ($_ -replace '(?i)[0-9a-f]{48}', '[redacted]') }
            throw '免安装版启动失败'
        }
        $run = Get-Content -LiteralPath "$state\portable\processes.json" -Raw | ConvertFrom-Json
        Test-LocalYearbook $run.port
        $dbId = (Get-FileHash "$state\portable\data\auto.cnf").Hash
        if ($attempt -eq 1) {
            $first = $dbId
            # 已下载过的源码入口应能复用同一个实例，不访问 GitHub 或重启数据库。
            $originalPath = $env:Path
            $shell = (Get-Command powershell.exe).Source
            try {
                $env:Path = "$env:WINDIR\System32;$env:WINDIR"
                '0' | & $shell -NoProfile -ExecutionPolicy Bypass -File "$PSScriptRoot\MyLife.ps1" -StateDirectory $state -NoBrowser
                if ($LASTEXITCODE -or (Test-Path -LiteralPath "$state\mode.txt")) { throw '取消启动失败' }
                '2' | & $shell -NoProfile -ExecutionPolicy Bypass -File "$PSScriptRoot\MyLife.ps1" -StateDirectory $state -NoBrowser
                if ($LASTEXITCODE -or [IO.File]::ReadAllText("$state\mode.txt") -ne 'Portable' -or
                    !(Get-Process -Id $run.app.id -ErrorAction SilentlyContinue)) { throw '免安装分支未复用应用' }
            } finally { $env:Path = $originalPath }
        } elseif ($dbId -ne $first) { throw '重启时数据库被替换' }
        powershell.exe -NoProfile -ExecutionPolicy Bypass -File $launcher -StateDirectory $state -Action Stop
        if ($LASTEXITCODE -or (Get-Process -Id $run.app.id,$run.db.id -ErrorAction SilentlyContinue)) {
            throw '免安装进程未正常退出'
        }
        $started = $false
    }
} finally {
    if ($started) { powershell.exe -NoProfile -ExecutionPolicy Bypass -File $launcher -StateDirectory $state -Action Stop }

    if (!$started -and (Split-Path -Parent $sandbox) -eq $env:TEMP -and
        (Split-Path -Leaf $sandbox) -match '^MyLife-[a-f0-9]{8}$') {
        Remove-Item -LiteralPath $sandbox -Recurse -Force
    }
}
