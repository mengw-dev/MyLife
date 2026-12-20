# PowerShell 7. 输入为完成构建的 JAR、Vite dist 和版本号。输出目录不放任何个人运行数据。
param(
    [Parameter(Mandatory)][string]$Version,
    [string]$Jar = "$PSScriptRoot\..\..\backend\target\MyLife-1.0.0-SNAPSHOT.jar",
    [string]$Web = "$PSScriptRoot\..\..\frontend\dist",
    [string]$Output = "$PSScriptRoot\..\..\target\windows"
)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$root = (Get-Item -LiteralPath "$PSScriptRoot\..\..").FullName
$Output = [IO.Path]::GetFullPath($Output)
$stage = Join-Path $Output "stage-$([guid]::NewGuid().ToString('N'))"
[void][IO.Directory]::CreateDirectory("$stage\deploy\windows")
[void][IO.Directory]::CreateDirectory("$stage\app")

function Expand-Runtime($Name, $Urls, $Sha, $Folder, $Destination) {
    $file = Join-Path $Output $Name
    if (!(Test-Path -LiteralPath $file)) {
        foreach ($url in $Urls) {
            try {
                Invoke-WebRequest $url -OutFile "$file.partial" -TimeoutSec 600
                [IO.File]::Move("$file.partial", $file)
                break
            } catch { Write-Warning $_.Exception.Message }
        }
    }
    if ((Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -ne $Sha) { throw "$Name SHA-256 校验失败" }
    if ($Destination -eq 'mysql') {
        # 保留许可、服务端、管理工具和运行库。跳过调试符号、开发包、未使用的分词词典。
        $zip = [IO.Compression.ZipFile]::OpenRead($file)
        try {
            foreach ($entry in $zip.Entries) {
                $path = $entry.FullName
                if (!$path.StartsWith("$Folder/") -or !$entry.Name -or $path -match '\.(pdb|lib)$') { continue }
                $relative = $path.Substring($Folder.Length + 1)
                if ($relative -match '^(include/|lib/mecab/)') { continue }
                if ($relative -match '\.exe$' -and $relative -notmatch '^bin/(mysqld|mysql|mysqladmin|mysqldump|mysqlcheck)\.exe$') { continue }
                $target = Join-Path "$stage\mysql" $relative
                [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($target))
                [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target)
            }
        } finally { $zip.Dispose() }
    } else {
        [IO.Compression.ZipFile]::ExtractToDirectory($file, $stage)
        [IO.Directory]::Move("$stage\$Folder", "$stage\$Destination")
    }
}

$mysql = 'mysql-8.4.13.1-winx64'
$jre = 'OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip'
Expand-Runtime "$mysql.zip" @(
    "https://cdn.mysql.com/Downloads/MySQL-8.4/$mysql.zip",
    "https://cdn.mysql.com/archives/mysql-8.4/$mysql.zip"
) 'B96B13299BD0E74DEAF543AE77D7AEA5DAC57BFAE24AE30902D8899912A43382' $mysql 'mysql'
Expand-Runtime $jre "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/$jre" 'E15EE1E54A5A3B38027A09CEDFA87BC3348D7DD3CE50866DD3D9671D7FFFC6C1' 'jdk-21.0.13.1+2-jre' 'java'

Copy-Item -LiteralPath $Jar -Destination "$stage\app\mylife.jar"
Copy-Item -LiteralPath $Web -Destination "$stage\app\web" -Recurse
foreach ($name in '启动MyLife.bat','停止MyLife.bat','LICENSE') {
    Copy-Item -LiteralPath "$root\$name" -Destination $stage
}
foreach ($name in 'MyLife.ps1','Portable.ps1','Release.ps1') {
    Copy-Item -LiteralPath "$PSScriptRoot\$name" -Destination "$stage\deploy\windows"
}
Copy-Item -LiteralPath "$PSScriptRoot\使用说明.txt" -Destination $stage
[IO.File]::WriteAllText("$stage\version.txt",$Version)
$archive = "$Output\MyLife-Windows-x64.zip"
[IO.Compression.ZipFile]::CreateFromDirectory($stage,"$archive.partial",[IO.Compression.CompressionLevel]::Optimal,$false,[Text.Encoding]::UTF8)
[IO.File]::Move("$archive.partial", $archive, $true)
$hash = (Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash
"$hash  MyLife-Windows-x64.zip" | Set-Content -LiteralPath "$archive.sha256" -Encoding ascii
Write-Host "已生成 $archive"
