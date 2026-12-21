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

# 正式标签使用独立的程序目录，数据库和媒体目录保持原位。
function Get-SourceReleaseTag {
    if (!(Test-Path -LiteralPath "$root\.git") -or !(Get-Command git.exe -ErrorAction SilentlyContinue)) { return }
    git.exe -C $root tag --points-at HEAD --list 'v*' --sort=-version:refname 2>$null |
        Where-Object { $_ -match '^v\d+\.\d+\.\d+$' } | Select-Object -First 1
}

function Get-PortablePackage {
    if ($bundled) { return $root }
    $tag = Get-SourceReleaseTag
    $package = "$state\package"
    if ($tag) {
        if ((Test-Path -LiteralPath "$package\version.txt") -and
            ([IO.File]::ReadAllText("$package\version.txt").Split(' ')[0] -eq $tag)) { return $package }
        $package = "$state\package-$tag"
    } else {
        $cached = Get-ChildItem -LiteralPath $state -Directory -Filter 'package-v*' |
            Where-Object { $_.Name -match '^package-v\d+\.\d+\.\d+$' -and (Test-Path -LiteralPath "$($_.FullName)\version.txt") } |
            Sort-Object { [version]$_.Name.Substring(9) } -Descending | Select-Object -First 1
        if ($cached) { $package = $cached.FullName }
    }
    if (Test-Path -LiteralPath "$package\version.txt") { return $package }
    $repo = 'mengw-dev/MyLife'
    $site = "https://github.com/$repo/releases"
    $archive = "$state\MyLife-Windows-x64.zip"
    try {
        $ref = if ($tag) { "tags/$tag" } else { 'latest' }
        $release = Invoke-RestMethod "https://api.github.com/repos/$repo/releases/$ref" -TimeoutSec 30
        if ($release.prerelease -or $release.draft -or ($tag -and $release.tag_name -ne $tag)) {
            throw '当前标签没有对应的正式发布。'
        }
        $asset = $release.assets | Where-Object name -eq 'MyLife-Windows-x64.zip'
        if (!$asset -or $asset.browser_download_url -notlike "$site/download/*") {
            throw '对应稳定版尚未提供 Windows 免安装包。'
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
