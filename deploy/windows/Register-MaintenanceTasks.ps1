[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string] $ConfigPath,

    [ValidatePattern('^[\p{L}\p{N} _-]+$')]
    [string] $TaskPrefix = 'MyLife Local'
)

$ErrorActionPreference = 'Stop'
$configFile = (Resolve-Path -LiteralPath $ConfigPath).ProviderPath
$python = (Get-Command pythonw.exe -CommandType Application).Source
$pythonConsole = Join-Path (Split-Path $python) 'python.exe'
$dockerDirectory = Split-Path (Get-Command docker.exe -CommandType Application).Source
$runner = Join-Path $PSScriptRoot 'maintenance_task.py'
& $pythonConsole $runner check $configFile $dockerDirectory
if ($LASTEXITCODE -ne 0) {
    throw 'Correct the MyLife maintenance configuration before registering tasks.'
}
$identity = [System.Security.Principal.WindowsIdentity]::GetCurrent()
$principal = New-ScheduledTaskPrincipal -UserId $identity.Name -LogonType Interactive -RunLevel Limited
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew `
    -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries

$now = Get-Date
$tasks = [ordered] @{
    backup = @(
        New-ScheduledTaskTrigger -Daily -At $now.Date.AddMinutes(210)
        New-ScheduledTaskTrigger -Daily -At $now.Date.AddMinutes(930)
    )
    monitor = @(New-ScheduledTaskTrigger -Once -At $now.AddMinutes(10) -RepetitionInterval (New-TimeSpan -Minutes 10))
}
$names = @($tasks.Keys | ForEach-Object { "$TaskPrefix $_" })
if (Get-ScheduledTask -TaskPath '\' -TaskName $names -ErrorAction SilentlyContinue) {
    throw 'MyLife tasks with this name already exist. Choose a distinct task prefix.'
}

$installed = @()
try {
    foreach ($kind in $tasks.Keys) {
        $name = "$TaskPrefix $kind"
        $arguments = '"{0}" {1} "{2}" "{3}"' -f $runner, $kind, $configFile, $dockerDirectory
        $action = New-ScheduledTaskAction -Execute $python -Argument $arguments -WorkingDirectory $PSScriptRoot
        Register-ScheduledTask -TaskPath '\' -TaskName $name -Action $action -Trigger $tasks[$kind] `
            -Principal $principal -Settings $settings | Out-Null
        $installed += $name
    }
} catch {
    foreach ($name in $installed) {
        Unregister-ScheduledTask -TaskPath '\' -TaskName $name -Confirm:$false
    }
    throw
}
Get-ScheduledTask -TaskPath '\' -TaskName $names
