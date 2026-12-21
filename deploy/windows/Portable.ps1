$portable = "$state\portable"
. "$PSScriptRoot\Release.ps1"

$runtimeFile = "$portable\processes.json"
$passwordFile = "$portable\passwords.json"

function Save-PortableRuntime($Run) {
    [IO.File]::WriteAllText("$runtimeFile.new", ($Run | ConvertTo-Json))
    if (Test-Path -LiteralPath $runtimeFile) {
        [IO.File]::Replace("$runtimeFile.new", $runtimeFile, "$runtimeFile.bak")
        Remove-Item -LiteralPath "$runtimeFile.bak" -ErrorAction SilentlyContinue
    } else {
        [IO.File]::Move("$runtimeFile.new", $runtimeFile)
    }
}

function Get-OwnedProcess($Record) {
    if (!$Record) { return }
    $process = Get-Process -Id $Record.id -ErrorAction SilentlyContinue
    if ($process -and $process.Path -eq $Record.path -and
        $process.StartTime.ToUniversalTime().Ticks.ToString() -eq $Record.started) {
        return $process
    }
}

function Get-ProcessRecord($Process) {
    if ($Process.HasExited) { throw "进程启动失败，请检查 $portable 下的日志。" }
    return @{
        id = $Process.Id
        started = $Process.StartTime.ToUniversalTime().Ticks.ToString()
        path = $Process.Path
    }
}

function Stop-Portable {
    if (!(Test-Path -LiteralPath $runtimeFile)) { return }
    $run = [IO.File]::ReadAllText($runtimeFile) | ConvertFrom-Json
    if ([IO.Path]::GetDirectoryName($run.stopFile) -ne $portable -or
        [IO.Path]::GetFileName($run.stopFile) -notmatch '^[a-f0-9]{32}\.stop$') {
        throw '停止标记路径异常，未修改任何文件。'
    }
    $app = Get-OwnedProcess $run.app
    if ($app) {
        Write-Host '正在停止 MyLife…'
        [IO.File]::WriteAllText($run.stopFile, '')
        if (!$app.WaitForExit(60000)) { throw '应用尚未退出，请稍后重试停止。数据库仍保留运行。' }
    }
    if (Test-Path -LiteralPath $run.stopFile) { Remove-Item -LiteralPath $run.stopFile }
    $db = Get-OwnedProcess $run.db
    if ($db) {
        Write-Host '正在关闭免安装版数据库…'
        $admin = Join-Path (Split-Path -Parent $db.Path) 'mysqladmin.exe'
        $packageRoot = [IO.Directory]::GetParent($db.Path).Parent.Parent.FullName
        $env:Path = "$packageRoot\java\bin;$env:Path"
        $env:MYSQL_PWD = ([IO.File]::ReadAllText($passwordFile) | ConvertFrom-Json).rootPassword
        try {
            & $admin --no-defaults --no-login-paths --protocol=tcp -h 127.0.0.1 "-P$($run.dbPort)" -u root --connect-timeout=5 shutdown
        } finally { $env:MYSQL_PWD = $null }
        if (!$db.WaitForExit(30000)) { throw "数据库未退出，请检查 $portable\mysql.log 后重试。" }
    }
    # 只移除本次启动创建的目录联接。Directory.Delete 不递归，也不会删除目标文件。
    if ($run.javaLink -and [IO.Path]::GetDirectoryName($run.javaLink) -eq $env:TEMP -and
        [IO.Path]::GetFileName($run.javaLink) -match '^MyLife-java-[a-f0-9]{32}$' -and
        (Get-Item -LiteralPath $run.javaLink -ErrorAction SilentlyContinue).LinkType -eq 'Junction') {
        [IO.Directory]::Delete($run.javaLink)
    }
    Remove-Item -LiteralPath $runtimeFile
}

function Get-RuntimeDirectory([string]$Directory) {
    # Windows 下 MySQL 和 Java 启动程序使用系统代码页解析参数。非本地文字优先使用同一目录的 NTFS 短路径。
    $encoding = [Text.Encoding]::Default
    if ($encoding.GetString($encoding.GetBytes($Directory)) -ceq $Directory) { return $Directory }
    $fs = New-Object -ComObject Scripting.FileSystemObject
    $short = $fs.GetFolder($Directory).ShortPath
    if ($short -and $encoding.GetString($encoding.GetBytes($short)) -ceq $short) { return $short }
    throw "运行环境无法识别该路径，请使用仅含英文字母及数字的本机目录：$Directory"
}

function Initialize-PortableDatabase($Server, $Options, $DatabaseHome) {
    if (Test-Path -LiteralPath "$portable\data\mysql.ibd") {
        if (!(Test-Path -LiteralPath $passwordFile)) {
            throw '数据目录已有数据库但缺少密码文件，请从备份恢复。不会重建数据库。'
        }
        return
    }
    if (Test-Path -LiteralPath "$portable\data") { throw '发现不完整的数据库，已停止以保护原文件。' }
    Write-Host '正在初始化免安装版的独立数据库…'
    $keys = @{ rootPassword = New-LocalPassword; password = New-LocalPassword }
    $init = "$DatabaseHome\init.sql"
    # 初始化不监听网络。两组密码只含随机十六进制字符，SQL 文件用完即删除。
    $sql = @"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$($keys.rootPassword)';
CREATE DATABASE mylife CHARACTER SET utf8mb4;
CREATE USER 'mylife_app'@'127.0.0.1' IDENTIFIED BY '$($keys.password)';
GRANT ALL ON mylife.* TO 'mylife_app'@'127.0.0.1';
"@
    $fresh = "$DatabaseHome\init-$([guid]::NewGuid().ToString('N'))"
    [IO.File]::WriteAllText($init, $sql, [Text.Encoding]::ASCII)
    try {
        $argsList = $Options + @('--initialize-insecure', "--datadir=""$fresh""", "--init-file=""$init""")
        $process = Start-Process -FilePath $Server -ArgumentList $argsList -WorkingDirectory $DatabaseHome -WindowStyle Hidden -Wait -PassThru
        if ($process.ExitCode -ne 0) { throw "数据库初始化失败（$($process.ExitCode)），请检查 $portable\mysql.log 和系统 VC++ x64 运行库。" }
        [IO.File]::WriteAllText($passwordFile, ($keys | ConvertTo-Json))
        [IO.Directory]::Move($fresh, "$portable\data")
    } finally {
        Remove-Item -LiteralPath $init
    }
}

function Wait-PortableDatabase($Process, $Package, $Port, $Password) {
    $env:MYSQL_PWD = $Password
    try {
        for ($i = 0; $i -lt 90; $i++) {
            if ($Process.HasExited) { break }
            $ErrorActionPreference = 'Continue'
            & "$Package\mysql\bin\mysql.exe" --no-defaults --no-login-paths --protocol=tcp -h 127.0.0.1 "-P$Port" -u mylife_app --connect-timeout=2 mylife -Nse 'SELECT 1' 2>$null | Out-Null
            if (!$LASTEXITCODE) { return }
            Start-Sleep -Seconds 1
        }
    } finally { $env:MYSQL_PWD = $null }
    throw "数据库未能就绪，请检查 $portable\mysql.log。"
}

function Start-Portable {
    if (![Environment]::Is64BitOperatingSystem) { throw '免安装版需要 64 位 Windows。' }
    $originalPackage = Get-PortablePackage
    $package = Get-RuntimeDirectory $originalPackage
    Write-Host "使用 Windows 免安装版 $([IO.File]::ReadAllText("$package\version.txt").Trim())"
    [void][IO.Directory]::CreateDirectory("$portable\media")
    # 不继承其他项目或生产环境的数据库、迁移及上传配置。仅修改启动脚本的子进程环境。
    foreach ($item in Get-ChildItem Env:) {
        if ($item.Name -match '^(SPRING_|MYLIFE_|SERVER_|DB_|MYSQL_|LOGGING_|JAVA_TOOL_OPTIONS$|_JAVA_OPTIONS$|JDK_JAVA_OPTIONS$)') {
            [Environment]::SetEnvironmentVariable($item.Name, $null, 'Process')
        }
    }
    $env:Path = "$package\java\bin;$env:Path"
    if (Test-Path -LiteralPath $runtimeFile) {
        $old = [IO.File]::ReadAllText($runtimeFile) | ConvertFrom-Json
        if ((Get-OwnedProcess $old.app) -and (Get-OwnedProcess $old.db)) {
            Write-Host '已有免安装版正在运行，将打开现有页面。如需切换版本，请先双击「停止MyLife.bat」再启动新版。'
            return Wait-MyLife $old.port {}
        }
        Stop-Portable
    }
    $dbHome = Get-RuntimeDirectory $portable
    $server = "$package\mysql\bin\mysqld.exe"
    $options = @('--no-defaults', "--basedir=""$package\mysql""", "--log-error=""$dbHome\mysql.log""",
        '--bind-address=127.0.0.1', '--mysqlx=OFF', '--skip-log-bin', '--no-monitor')
    Initialize-PortableDatabase $server $options $dbHome
    $keys = [IO.File]::ReadAllText($passwordFile) | ConvertFrom-Json
    $run = @{
        dbPort = Find-LocalPort 13306
        stopFile = "$portable\$([guid]::NewGuid().ToString('N')).stop"
    }
    Write-Host '正在启动免安装版数据库…'
    $argsList = $options + @("--datadir=""$dbHome\data""", "--port=$($run.dbPort)")
    $db = Start-Process -FilePath $server -ArgumentList $argsList -WorkingDirectory $dbHome -WindowStyle Hidden -PassThru
    $run.db = Get-ProcessRecord $db
    Save-PortableRuntime $run
    try {
        Wait-PortableDatabase $db $package $run.dbPort $keys.password
        $run.port = Find-LocalPort 8088
        $env:DB_HOST = '127.0.0.1'
        $env:DB_PORT = $run.dbPort
        $env:DB_PASSWORD = $keys.password
        $env:MYLIFE_UPLOAD_DIR = "$portable\media"
        $env:MYLIFE_STOP_FILE = $run.stopFile
        $env:LOGGING_FILE_NAME = "$portable\app.log"
        $argsList = @('-Dfile.encoding=UTF-8', '-jar', 'mylife.jar', '--spring.profiles.active=quickstart',
            '--spring.config.location=classpath:/', '--server.address=127.0.0.1', "--server.port=$($run.port)")
        # JVM 加载本地 DLL 时会把短路径展开成长路径。仅跨代码页时用临时联接提供可识别路径。
        $javaPackage = $package
        if ($package -ne $originalPackage) {
            $run.javaLink = Join-Path $env:TEMP "MyLife-java-$([guid]::NewGuid().ToString('N'))"
            [void](New-Item -ItemType Junction -Path $run.javaLink -Target $originalPackage)
            $javaPackage = $run.javaLink
            Save-PortableRuntime $run
        }
        $app = Start-Process -FilePath "$javaPackage\java\bin\java.exe" -ArgumentList $argsList -WorkingDirectory "$javaPackage\app" -WindowStyle Hidden -PassThru
        $env:DB_PASSWORD = $null
        $run.app = Get-ProcessRecord $app
        Save-PortableRuntime $run
        return Wait-MyLife $run.port {
            if ($app.HasExited -or $db.HasExited) { throw "启动失败，请检查 $portable\app.log 和 mysql.log。" }
        }
    } catch {
        Stop-Portable
        throw
    }
}
