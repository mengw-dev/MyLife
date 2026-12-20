$dockerState = "$state\docker.json"
$composeFile = "$root\deploy\compose.quickstart.yaml"

function Get-DockerEngine {
    $ErrorActionPreference = 'Continue'
    docker.exe info --format '{{.OSType}}' 2>$null
}

function Connect-LocalDocker([switch]$Install) {
    $bin = "$env:ProgramFiles\Docker\Docker\resources\bin"
    if (!(Get-Command docker.exe -ErrorAction SilentlyContinue) -and (Test-Path "$bin\docker.exe")) {
        $env:Path = "$bin;$env:Path"
    }
    if (!(Get-Command docker.exe -ErrorAction SilentlyContinue)) {
        if (!$Install) { throw '未找到 Docker，无法停止源码版。' }
        if (!(Get-Command winget.exe -ErrorAction SilentlyContinue)) {
            Start-Process 'https://docs.docker.com/desktop/setup/install/windows-install/'
            throw '已打开官方安装页。安装并启动 Docker Desktop 后，请再次双击启动。'
        }
        Write-Host '将通过 winget 安装 Docker Desktop。请按系统提示确认。'
        winget.exe install --id Docker.DockerDesktop --exact --source winget | Out-Host
        if ($LASTEXITCODE) { throw '安装未完成。请检查安装提示，或改选 Windows 免安装版。' }
        $env:Path = "$bin;$env:Path"
    }
    if (!(Get-Command docker.exe -ErrorAction SilentlyContinue)) {
        throw '请按照 Docker 安装提示完成设置或重启电脑，再双击启动。'
    }
    # 拒绝远程 daemon，防止误将源码和体验数据发到另一台机器。
    $endpoint = docker.exe context inspect --format '{{.Endpoints.docker.Host}}'
    if ($LASTEXITCODE -ne 0 -or $endpoint -notlike 'npipe:////./pipe/*' -or
        ($env:DOCKER_HOST -and $env:DOCKER_HOST -notlike 'npipe:////./pipe/*')) {
        throw '请切换到本机 Docker Desktop 的 Linux 容器环境。'
    }
    # Windows PowerShell 5.1 会将未启动引擎时的 stderr 转为异常。
    $engine = Get-DockerEngine
    if (!$engine -and $Install) {
        Write-Host '正在启动 Docker Desktop。首次使用请完成 Docker 窗口中的设置。'
        docker.exe desktop start --timeout 180 | Out-Host
        $engine = Get-DockerEngine
    }
    if ($engine -ne 'linux') { throw '本机 Docker 引擎未就绪。请启动 Docker Desktop 并使用 Linux 容器。' }
    docker.exe compose version | Out-Host
    if ($LASTEXITCODE) { throw '请安装含 Compose 的 Docker Desktop。' }
}

function Set-ComposeEnvironment($Config) {
    $env:QUICK_ROOT_PASSWORD = $Config.rootPassword
    $env:QUICK_DB_PASSWORD = $Config.password
    $env:QUICK_PORT = $Config.port
    $env:COMPOSE_DISABLE_ENV_FILE = '1'
    $env:COMPOSE_REMOVE_ORPHANS = '0'
}

function Start-LocalDocker {
    Connect-LocalDocker -Install
    if (!(Test-Path -LiteralPath $dockerState)) {
        $config = @{
            project = "mylife-local-$([guid]::NewGuid().ToString('N').Substring(0,10))"
            rootPassword = New-LocalPassword
            password = New-LocalPassword
            port = 8088
        }
        [IO.File]::WriteAllText($dockerState, ($config | ConvertTo-Json))
    }
    $config = Get-Content -Raw -LiteralPath $dockerState | ConvertFrom-Json
    Set-ComposeEnvironment $config
    $compose = @('compose', '-p', $config.project, '-f', $composeFile)
    $running = docker.exe @compose ps --status running -q app
    if ($LASTEXITCODE) { throw '无法获取本机体验容器状态。' }
    if (!$running) {
        $config.port = Find-LocalPort $config.port
        $env:QUICK_PORT = $config.port
        [IO.File]::WriteAllText($dockerState, ($config | ConvertTo-Json))
    }
    Write-Host '正在用本地源码构建并启动。首次运行需联网下载镜像和依赖。'
    docker.exe @compose up -d --build | Out-Host
    if ($LASTEXITCODE) { throw 'Docker 构建或启动失败，请查看上方输出并检查网络、磁盘及端口。' }
    try {
        return Wait-MyLife $config.port {
            if (!(docker.exe @compose ps --status running -q app)) { throw 'MyLife 容器已退出。' }
        }
    } catch {
        docker.exe @compose logs --tail 30 app | Out-Host
        throw
    }
}

function Stop-LocalDocker {
    if (!(Test-Path -LiteralPath $dockerState)) { return }
    Connect-LocalDocker
    $config = Get-Content -Raw -LiteralPath $dockerState | ConvertFrom-Json
    Set-ComposeEnvironment $config
    docker.exe compose -p $config.project -f $composeFile stop | Out-Host
    if ($LASTEXITCODE) { throw '未能停止 MyLife 体验容器。' }
}
