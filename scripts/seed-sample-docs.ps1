param(
    [switch]$Rebuild,
    [switch]$ForceReparse
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$backendDir = Join-Path $root "backend"
$envFile = Join-Path $root ".env"
$sampleDocsDir = Join-Path $root "docs\sample-docs"

function Get-JavaMajorVersion {
    param([string]$JavaExe)
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $output = cmd /c "`"$JavaExe`" -version 2>&1" | Out-String
        if ($output -match 'version "(\d+)(?:\.(\d+))?') {
            $major = [int]$Matches[1]
            if ($major -eq 1 -and $Matches[2]) {
                return [int]$Matches[2]
            }
            return $major
        }
    } catch {
        return 0
    } finally {
        $ErrorActionPreference = $prev
    }
    return 0
}

function Test-TcpPort {
    param([string]$HostName, [int]$Port, [int]$TimeoutMs = 800)
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $iar = $client.BeginConnect($HostName, $Port, $null, $null)
        if (-not $iar.AsyncWaitHandle.WaitOne($TimeoutMs, $false)) {
            return $false
        }
        $client.EndConnect($iar)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

# 1. 加载 .env 环境变量（不回显密钥内容）
if (Test-Path $envFile) {
    Get-Content $envFile -Encoding UTF8 | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
            $idx = $line.IndexOf("=")
            $key = $line.Substring(0, $idx).Trim()
            $val = $line.Substring($idx + 1).Trim()
            [Environment]::SetEnvironmentVariable($key, $val, "Process")
        }
    }
    Write-Host "已加载 .env 环境变量。" -ForegroundColor Cyan
}

# 2. 自动探测 JDK 17+
$selectedJavaExe = $null
$selectedJavaDesc = $null
if (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME)) {
    $candidate = Join-Path $env:JAVA_HOME "bin\java.exe"
    if (Test-Path $candidate) {
        $ver = Get-JavaMajorVersion -JavaExe $candidate
        if ($ver -ge 17) {
            $env:PATH = "$(Join-Path $env:JAVA_HOME 'bin');$env:PATH"
            $selectedJavaExe = $candidate
            $selectedJavaDesc = "$candidate (JDK $ver)"
        }
    }
}

if (-not $selectedJavaExe) {
    $cmd = Get-Command java -ErrorAction SilentlyContinue
    if ($cmd) {
        $ver = Get-JavaMajorVersion -JavaExe $cmd.Source
        if ($ver -ge 17) {
            $selectedJavaExe = $cmd.Source
            $selectedJavaDesc = "$($cmd.Source) (JDK $ver)"
        }
    }
}

if (-not $selectedJavaExe) {
    Write-Host "[错误] 未检测到 JDK 17 及以上版本。请安装 JDK 17+ 并配置系统 JAVA_HOME，或在根目录 .env 中添加 JAVA_HOME=你的JDK17路径。" -ForegroundColor Red
    exit 1
}

# 3. 检查基础设施端口（MySQL 3307 / Redis 6380 / MinIO 9000）
$infraPorts = @(
    @{ Name = "MySQL"; Port = 3307 },
    @{ Name = "Redis Stack"; Port = 6380 },
    @{ Name = "MinIO"; Port = 9000 }
)
foreach ($svc in $infraPorts) {
    if (-not (Test-TcpPort -HostName "127.0.0.1" -Port $svc.Port)) {
        Write-Host "[错误] 未检测到 $($svc.Name) 端口 (127.0.0.1:$($svc.Port))。请先启动 Docker deploy 容器组或运行 .\scripts\start-infra.ps1。" -ForegroundColor Red
        exit 1
    }
}

Write-Host "使用 Java: $selectedJavaDesc" -ForegroundColor Cyan
Write-Host "示例文档目录: $sampleDocsDir" -ForegroundColor Cyan

Push-Location $backendDir
try {
    $targetDir = Join-Path $backendDir "target"
    $jar = $null
    if ((Test-Path $targetDir) -and (-not $Rebuild)) {
        $jar = Get-ChildItem -Path $targetDir -Filter "knowpulse-backend-*.jar" -File |
            Where-Object { $_.Name -notlike "*.original" } |
            Select-Object -First 1
    }

    if (-not $jar) {
        if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
            Write-Host "[错误] 未找到已打包 JAR 且未检测到 Maven (mvn)，无法构建。" -ForegroundColor Red
            exit 1
        }
        Write-Host "正在打包后端 JAR (mvn package -DskipTests)..." -ForegroundColor Yellow
        mvn -s .mvn/settings.xml package -DskipTests
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        $jar = Get-ChildItem -Path $targetDir -Filter "knowpulse-backend-*.jar" -File |
            Where-Object { $_.Name -notlike "*.original" } |
            Select-Object -First 1
    }

    if (-not $jar) {
        Write-Host "[错误] 未找到 knowpulse-backend-*.jar。" -ForegroundColor Red
        exit 1
    }

    Write-Host "正在执行一次性幂等初始化并解析示例文档..." -ForegroundColor Green
    $javaArgs = @(
        "-jar", $jar.FullName,
        "--server.port=0",
        "--knowpulse.seed.run-once=true",
        "--knowpulse.seed.sample-docs-enabled=true",
        "--knowpulse.seed.sample-docs-dir=$sampleDocsDir"
    )
    if ($ForceReparse) {
        $javaArgs += "--knowpulse.seed.force-reparse=true"
    }
    & $selectedJavaExe @javaArgs
    $code = $LASTEXITCODE
    if ($code -ne 0) {
        Write-Host "[错误] 初始化脚本执行失败，退出码: $code" -ForegroundColor Red
        exit $code
    }
    Write-Host "全部演示用户、知识库与多格式示例文档已幂等导入并完成向量化！" -ForegroundColor Green
} finally {
    Pop-Location
}
