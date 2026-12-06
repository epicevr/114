param(
    [int]$TimeoutSeconds = 360,
    [string]$Username = "IDLTest",
    [switch]$Evolved
)
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
foreach ($n in @('HTTP_PROXY','http_proxy','HTTPS_PROXY','https_proxy','ALL_PROXY','all_proxy')) {
    try { [Environment]::SetEnvironmentVariable($n, $null, 'Process') } catch { }
}

$root = "D:\Gong Zuo Qu\vangogh-dlc"
$gameDir = "D:/.minecraft/11111/.minecraft/versions/1.20.1-Forge_47.4.23"
$mcRoot = "D:/.minecraft/11111/.minecraft"
$libDir = Join-Path $mcRoot "libraries"
$assetsDir = Join-Path $mcRoot "assets"
$natives = Join-Path $gameDir "1.20.1-Forge_47.4.23-natives"
$java = "C:/Users/21785/AppData/Roaming/.minecraft/runtime/java-runtime-delta/bin/java.exe"
$versionJson = Join-Path $gameDir "1.20.1-Forge_47.4.23.json"

if (-not (Test-Path $java)) { throw "java missing: $java" }
$o = Get-Content $versionJson -Raw -Encoding UTF8 | ConvertFrom-Json

function Rule-Allows($rules) {
    if (-not $rules) { return $true }
    $allowed = $false
    foreach ($r in $rules) {
        $match = $true
        if ($r.os) {
            if ($r.os.name -and $r.os.name -ne "windows") { $match = $false }
            if ($r.os.arch -and $r.os.arch -ne "x86_64") { $match = $false }
        }
        if ($r.features) {
            foreach ($p in $r.features.PSObject.Properties) { if (-not $p.Value) { $match = $false } }
        }
        if ($match) { $allowed = ($r.action -eq "allow") }
    }
    return $allowed
}

$cpList = New-Object System.Collections.Generic.List[string]
$missing = New-Object System.Collections.Generic.List[string]
foreach ($lib in $o.libraries) {
    if (-not (Rule-Allows $lib.rules)) { continue }
    $rel = $lib.downloads.artifact.path
    if (-not $rel) { continue }
    $full = Join-Path $libDir $rel
    if (-not (Test-Path $full)) { $missing.Add($rel) | Out-Null; continue }
    $cpList.Add($full) | Out-Null
}
$cpList.Add((Join-Path $gameDir "1.20.1-Forge_47.4.23.jar")) | Out-Null
if ($missing.Count -gt 0) {
    Write-Host "[launch] WARN missing libraries: $($missing.Count)"
    $missing | Select-Object -First 5 | ForEach-Object { Write-Host "  - $_" }
}

$moduleJars = @(
    "cpw\mods\bootstraplauncher\1.1.2\bootstraplauncher-1.1.2.jar",
    "cpw\mods\securejarhandler\2.1.10\securejarhandler-2.1.10.jar",
    "org\ow2\asm\asm-commons\9.9.1\asm-commons-9.9.1.jar",
    "org\ow2\asm\asm-util\9.9.1\asm-util-9.9.1.jar",
    "org\ow2\asm\asm-analysis\9.9.1\asm-analysis-9.9.1.jar",
    "org\ow2\asm\asm-tree\9.9.1\asm-tree-9.9.1.jar",
    "org\ow2\asm\asm\9.9.1\asm-9.9.1.jar",
    "net\minecraftforge\JarJarFileSystems\0.3.19\JarJarFileSystems-0.3.19.jar"
) | ForEach-Object { Join-Path $libDir $_ }

$jvmArgs = @(
    "-Xms2G", "-Xmx6G", "-XX:+UseG1GC",
    "-Dvangogh.selftest=true",
    "-Dvangogh.selftest.evolved=$($Evolved.IsPresent.ToString().ToLower())",
    "-Didl.smoke.modmenu=1",
    "-Djava.library.path=$natives",
    "-Djna.tmpdir=$natives",
    "-Dorg.lwjgl.system.SharedLibraryExtractPath=$natives",
    "-Dio.netty.native.workdir=$natives",
    "-Dminecraft.launcher.brand=IDLTest",
    "-Dminecraft.launcher.version=1.0",
    "-Djava.net.preferIPv6Addresses=system",
    "-DignoreList=bootstraplauncher,securejarhandler,asm-commons,asm-util,asm-analysis,asm-tree,asm,JarJarFileSystems,client-extra,fmlcore,javafmllanguage,lowcodelanguage,mclanguage,forge-,1.20.1-Forge_47.4.23.jar",
    "-DmergeModules=jna-5.10.0.jar,jna-platform-5.10.0.jar",
    "-DlibraryDirectory=$libDir",
    "-cp", ($cpList -join ";"),
    "-p", ($moduleJars -join ";"),
    "--add-modules", "ALL-MODULE-PATH",
    "--add-opens", "java.base/java.util.jar=cpw.mods.securejarhandler",
    "--add-opens", "java.base/java.lang.invoke=cpw.mods.securejarhandler",
    "--add-exports", "java.base/sun.security.util=cpw.mods.securejarhandler",
    "--add-exports", "jdk.naming.dns/com.sun.jndi.dns=java.naming"
)

$uuid = [guid]::NewGuid().ToString()
$gameArgs = @(
    "--username", $Username,
    "--version", "1.20.1-Forge_47.4.23",
    "--gameDir", $gameDir,
    "--assetsDir", $assetsDir,
    "--assetIndex", "5",
    "--uuid", $uuid,
    "--accessToken", "0",
    "--clientId", "0",
    "--xuid", "0",
    "--userType", "legacy",
    "--versionType", "release",
    "--launchTarget", "forgeclient",
    "--fml.forgeVersion", "47.4.23",
    "--fml.mcVersion", "1.20.1",
    "--fml.forgeGroup", "net.minecraftforge",
    "--fml.mcpVersion", "20230612.114412",
    "--quickPlaySingleplayer", "VangoghSelfTest"
)

$outDir = Join-Path $root "out"
[System.IO.Directory]::CreateDirectory($outDir) | Out-Null
$stdoutLog = Join-Path $outDir "smoke-stdout.log"
$stderrLog = Join-Path $outDir "smoke-stderr.log"
foreach ($f in @($stdoutLog, $stderrLog)) { if (Test-Path $f) { [System.IO.File]::Delete($f) } }

$latest = Join-Path $gameDir "logs\latest.log"
if (Test-Path $latest) { Rename-Item $latest ("latest-" + (Get-Date -Format "yyyyMMdd-HHmmss") + ".log") -Force }

Write-Host "[launch] classpath entries: $($cpList.Count), missing: $($missing.Count)"
Write-Host "[launch] starting client ..."
$proc = Start-Process -FilePath $java -ArgumentList ($jvmArgs + @([string]$o.mainClass) + $gameArgs) -WorkingDirectory $gameDir -RedirectStandardOutput $stdoutLog -RedirectStandardError $stderrLog -PassThru
$startAt = Get-Date

function Read-Text([string]$path) {
    if (-not (Test-Path $path)) { return "" }
    try { return (Get-Content $path -Raw -Encoding UTF8 -ErrorAction Stop) } catch { return "" }
}

$hit = $false
$hitSource = ""
$deadline = $startAt.AddSeconds($TimeoutSeconds)
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 3
    if ($proc.HasExited) { break }
    foreach ($src in @($latest, $stdoutLog)) {
        $txt = Read-Text $src
        if ($txt -and ($txt.Contains("[Selftest] DONE") -or $txt.Contains("[Vangogh] 职业注入失败") -or $txt.Contains("Mixin apply failed") -or $txt.Contains("InjectionError"))) { $hit = $true; $hitSource = $src; break }
    }
    if ($hit) { break }
}

if ($hit) {
    Write-Host "[launch] marker found in $(Split-Path -Leaf $hitSource), settling 8s ..."
    Start-Sleep -Seconds 8
}
$elapsed = [math]::Round(((Get-Date) - $startAt).TotalSeconds, 1)
if (-not $proc.HasExited) {
    Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 2
} else {
    Write-Host "[launch] process exited early, code=$($proc.ExitCode)"
}
Write-Host "[launch] elapsed: ${elapsed}s, marker: $hit"

$patterns = "\[Selftest|\[Vangogh|Exception|ERROR\]|Crash|crash|Mixin|mixin|Missing|missing|Failed|failed"
Write-Host ""
Write-Host "===== latest.log summary ====="
$txt = Read-Text $latest
if (-not $txt) { Write-Host "(latest.log not found)" }
else {
    $lines = $txt -split "`r?`n" | Where-Object { $_ -match $patterns }
    $lines | Select-Object -Last 120 | ForEach-Object { Write-Host $_ }
}
Write-Host ""
Write-Host "===== stdout tail ====="
$so = Read-Text $stdoutLog
if ($so) { ($so -split "`r?`n" | Select-Object -Last 40) | ForEach-Object { Write-Host $_ } }
Write-Host ""
Write-Host "===== stderr tail ====="
$se = Read-Text $stderrLog
if ($se) { ($se -split "`r?`n" | Select-Object -Last 40) | ForEach-Object { Write-Host $_ } }

$crashes = Get-ChildItem (Join-Path $gameDir "crash-reports") -Filter "*.txt" -ErrorAction SilentlyContinue |
    Where-Object { $_.LastWriteTime -gt $startAt } | Sort-Object LastWriteTime -Descending
Write-Host ""
if ($crashes) {
    Write-Host "===== NEW CRASH REPORTS ====="
    foreach ($c in $crashes) {
        Write-Host "file: $($c.Name)"
        (Get-Content $c.FullName -TotalCount 30) | ForEach-Object { Write-Host $_ }
    }
    exit 1
}
if (-not $hit) { Write-Host "[launch] FAILED: marker not found"; exit 1 }
exit 0
