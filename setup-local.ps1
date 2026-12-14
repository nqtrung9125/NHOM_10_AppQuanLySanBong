param(
    [string]$SqlServer = "",
    [switch]$ForceConfig
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

function Resolve-SqlInstance {
    $services = Get-Service | Where-Object { $_.Name -match '^MSSQL(\$.+|SERVER)$' -and $_.Status -eq 'Running' }
    if (-not $services) {
        throw "Không tìm thấy dịch vụ SQL Server đang chạy (MSSQLSERVER / MSSQL`$SQLEXPRESS / MSSQL`$SQLDEV). Hãy mở Services bật SQL Server hoặc truyền -SqlServer."
    }
    $names = @($services | ForEach-Object { $_.Name })
    if ($names -contains 'MSSQL$SQLDEV') { return '.\SQLDEV' }
    if ($names -contains 'MSSQLSERVER') { return 'localhost' }
    if ($names -contains 'MSSQL$SQLEXPRESS') { return '.\SQLEXPRESS' }
    $first = $names[0]
    if ($first -match '^MSSQL\$(.+)$') { return ".\$($Matches[1])" }
    return 'localhost'
}

if ([string]::IsNullOrWhiteSpace($SqlServer)) {
    $SqlServer = Resolve-SqlInstance
}
Write-Host "Using SQL Server: $SqlServer" -ForegroundColor Cyan

if ($SqlServer -in @('localhost', '.', '127.0.0.1')) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $iar = $client.BeginConnect('127.0.0.1', 1433, $null, $null)
        $ok = $iar.AsyncWaitHandle.WaitOne(1500, $false) -and $client.Connected
        if (-not $ok) {
            Write-Warning "Cổng TCP 1433 trên localhost chưa mở. Nếu .NET API báo lỗi SQL (-1 / error 26), hãy mở SQL Server Configuration Manager -> Protocols -> bật TCP/IP -> Restart dịch vụ SQL Server."
        }
    } catch {
        Write-Warning "Không kiểm tra được cổng TCP 1433 trên localhost."
    } finally {
        $client.Close()
    }
}

$dbCheck = sqlcmd -S $SqlServer -E -C -h -1 -W -Q "SET NOCOUNT ON; SELECT ISNULL(DB_ID(N'LTTD_Nhom10_VaoSan'), 0);"
if ($LASTEXITCODE -ne 0) {
    throw "Không kết nối được SQL Server '$SqlServer' bằng sqlcmd."
}

if (($dbCheck | Out-String).Trim() -eq '0') {
    Write-Host "Creating database LTTD_Nhom10_VaoSan..." -ForegroundColor Cyan
    sqlcmd -S $SqlServer -I -E -C -b -f 65001 -i ".\docs\dbQLSanBong_Nhom10_VaoSan.sql"
    if ($LASTEXITCODE -ne 0) { throw "Lỗi khi chạy dbQLSanBong_Nhom10_VaoSan.sql" }
} else {
    Write-Host "Database LTTD_Nhom10_VaoSan already exists, skipping base schema." -ForegroundColor Yellow
}

$scripts = @(
    "docs\01-auth-phone.sql",
    "docs\02-reception-shift-swap.sql",
    "docs\03-reception-notifications.sql",
    "docs\04-customer-social-features.sql",
    "docs\05-management-notifications.sql",
    "docs\06-admin-account-security.sql",
    "docs\07-admin-employee-role-security.sql",
    "docs\08-admin-court-type-capacity.sql",
    "docs\09-demo-accounts.sql"
)
foreach ($script in $scripts) {
    Write-Host "Running $script..." -ForegroundColor Cyan
    sqlcmd -S $SqlServer -I -E -C -b -f 65001 -i ".\$script"
    if ($LASTEXITCODE -ne 0) { throw "Lỗi khi chạy $script" }
}

$localFile = Join-Path $root "backend\VaoSan.API\appsettings.Local.json"
if ($ForceConfig -or -not (Test-Path $localFile)) {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    $key = [Convert]::ToBase64String($bytes)

    $cfg = [ordered]@{
        ConnectionStrings = [ordered]@{
            VaoSan = "Server=$SqlServer;Database=LTTD_Nhom10_VaoSan;Integrated Security=True;Encrypt=True;TrustServerCertificate=True"
        }
        Jwt = [ordered]@{
            SigningKey = $key
        }
    }
    $cfg | ConvertTo-Json -Depth 4 | Set-Content -Path $localFile -Encoding UTF8
    Write-Host "Created $localFile" -ForegroundColor Green
} else {
    Write-Host "$localFile already exists (pass -ForceConfig to overwrite)." -ForegroundColor Yellow
}

Write-Host ""
Write-Host "Setup completed! Run Backend with:" -ForegroundColor Green
Write-Host "  dotnet run --project backend/VaoSan.API/VaoSan.API.csproj" -ForegroundColor White
