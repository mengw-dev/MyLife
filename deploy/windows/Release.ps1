# 仅下载官方仓库的稳定发布。校验 GitHub 为该附件记录的 SHA-256 后再解压。
function Install-PortableArchive([string]$Archive, [string]$Digest, [string]$Destination) {
    if ($Digest -notmatch '^sha256:[0-9a-f]{64}$' -or
        "sha256:$((Get-FileHash -LiteralPath $Archive -Algorithm SHA256).Hash)" -ne $Digest) {
        throw '免安装包校验失败，未解压。请检查网络并重新下载。'
    }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $staging = "$Destination-$([guid]::NewGuid().ToString('N'))"
    [IO.Compression.ZipFile]::ExtractToDirectory($Archive, $staging)
    foreach ($file in 'app\mylife.jar','app\web\index.html','java\bin\java.exe','mysql\bin\mysqld.exe','version.txt') {
        if (!(Test-Path -LiteralPath "$staging\$file" -PathType Leaf)) { throw "免安装包缺少 $file。" }
    }
    [IO.Directory]::Move($staging, $Destination)
}

function Get-PortablePackage {
    if ($bundled) { return $root }
    $package = "$state\package"
    if (Test-Path -LiteralPath "$package\version.txt") { return $package }
    $repo = 'mengw-dev/MyLife'
    $site = "https://github.com/$repo/releases"
    $archive = "$state\MyLife-Windows-x64.zip"
    try {
        $release = Invoke-RestMethod "https://api.github.com/repos/$repo/releases/latest" -TimeoutSec 30
        $asset = $release.assets | Where-Object name -eq 'MyLife-Windows-x64.zip'
        if (!$asset -or $asset.browser_download_url -notlike "$site/download/*") {
            throw '最新稳定版尚未提供 Windows 免安装包。'
        }
        Write-Host "正在下载 $($release.tag_name) 免安装包，不包含本地源码改动。"
        $client = New-Object Net.WebClient
        try { $client.DownloadFile($asset.browser_download_url, $archive) }
        finally { $client.Dispose() }
        Install-PortableArchive $archive $asset.digest $package
        Remove-Item -LiteralPath $archive
        return $package
    } catch {
        throw "无法获取 Windows 免安装包。请确认已有正式发布并可访问 GitHub。可在 $site 手动下载并解压启动，或改用 Docker。$($_.Exception.Message)"
    }
}
