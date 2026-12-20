param(
    [switch]$Fast
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$backendDir = Join-Path $root "backend"
$envFile = Join-Path $root ".env"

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
} else {
    Write-Host "[提示] 未检测到 .env 文件，已使用默认开发配置。如需使用 DeepSeek 问答，请先复制 .env.example 为 .env 并填入 DEEPSEEK_API_KEY。" -ForegroundColor Yellow
}

if ([string]::IsNullOrWhiteSpace($env:DEEPSEEK_API_KEY) -or $env:DEEPSEEK_API_KEY -eq "sk-your-deepseek-api-key") {
    Write-Host "[提示] 当前未配置有效的 DEEPSEEK_API_KEY，登录、文档管理与看板可正常使用，但流式问答调用大模型时会失败。" -ForegroundColor Yellow
}

# 2. 自动探测 JDK 17+（优先使用 .env 或系统环境变量中的 JAVA_HOME，其次探测 PATH）
$selectedJava = $null
if (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME)) {
    $candidate = Join-Path $env:JAVA_HOME "bin\java.exe"
    if (Test-Path $candidate) {
        $ver = Get-JavaMajorVersion -JavaExe $candidate
        if ($ver -ge 17) {
            $env:PATH = "$(Join-Path $env:JAVA_HOME 'bin');$env:PATH"
            $selectedJava = "$candidate (JDK $ver)"
        }
    }
}

if (-not $selectedJava) {
    $cmd = Get-Command java -ErrorAction SilentlyContinue
    if ($cmd) {
        $ver = Get-JavaMajorVersion -JavaExe $cmd.Source
        if ($ver -ge 17) {
            $selectedJava = "$($cmd.Source) (JDK $ver)"
        }
    }
}

if (-not $selectedJava) {
    Write-Host "[错误] 未检测到 JDK 17 及以上版本。请安装 JDK 17+ 并配置系统 JAVA_HOME，或在根目录 .env 中添加 JAVA_HOME=你的JDK17路径。" -ForegroundColor Red
    exit 1
}

# 3. 检查底层 MySQL 端口 (3307) 是否已就绪
if (-not (Test-TcpPort -HostName "127.0.0.1" -Port 3307)) {
    Write-Host "[错误] 未检测到本地 MySQL 端口 (127.0.0.1:3307)。请先打开 Docker Desktop 并运行 .\scripts\start-infra.ps1（或在 Docker Desktop 中启动 deploy 容器组）。" -ForegroundColor Red
    exit 1
}

Write-Host "使用 Java: $selectedJava" -ForegroundColor Cyan

Push-Location $backendDir
try {
    if ($Fast) {
        $targetDir = Join-Path $backendDir "target"
        $minFatJarBytes = 10MB
        $jar = $null
        if (Test-Path $targetDir) {
            $jar = Get-ChildItem -Path $targetDir -Filter "knowpulse-backend-*.jar" -File |
                Where-Object { $_.Name -notlike "*.original" -and $_.Length -ge $minFatJarBytes } |
                Select-Object -First 1
        }
        if (-not $jar) {
            if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
                Write-Host "[错误] 未找到完整的可执行 JAR 且未检测到 Maven (mvn)，无法执行打包。" -ForegroundColor Red
                exit 1
            }
            Write-Host "未找到完整 Fat JAR，正在重新打包 (mvn package -DskipTests)..." -ForegroundColor Yellow
            mvn -s .mvn/settings.xml package -DskipTests
            if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
            $jar = Get-ChildItem -Path $targetDir -Filter "knowpulse-backend-*.jar" -File |
                Where-Object { $_.Name -notlike "*.original" -and $_.Length -ge $minFatJarBytes } |
                Select-Object -First 1
        }
        if (-not $jar) {
            Write-Host "[错误] 打包后未找到有效可执行 JAR。" -ForegroundColor Red
            exit 1
        }
        $runCacheDir = Join-Path $targetDir "run-cache"
        if (-not (Test-Path $runCacheDir)) {
            New-Item -ItemType Directory -Path $runCacheDir -Force | Out-Null
        }
        $runningJar = Join-Path $runCacheDir "knowpulse-running.jar"
        Copy-Item -Path $jar.FullName -Destination $runningJar -Force
        Write-Host "正在以快速模式启动 KnowPulse 后端服务 (run-cache/$($jar.Name) -> http://localhost:8080)..." -ForegroundColor Green
        java -jar $runningJar
    } else {
        if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
            Write-Host "[错误] 未检测到 Maven (mvn) 命令，请先安装 Maven 3.8+ 并加入系统 PATH。" -ForegroundColor Red
            exit 1
        }
        Write-Host "正在启动 KnowPulse 后端服务 (http://localhost:8080)..." -ForegroundColor Green
        mvn -s .mvn/settings.xml spring-boot:run
    }
} finally {
    Pop-Location
}
