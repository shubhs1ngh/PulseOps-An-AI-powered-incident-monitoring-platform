$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
function New-LocalSecret {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    return [BitConverter]::ToString($bytes).Replace("-", "")
}
if (!(Test-Path .env)) {
    $settings = Get-Content .env.example
    $settings = $settings -replace '^DB_PASSWORD=$', "DB_PASSWORD=$(New-LocalSecret)"
    $settings = $settings -replace '^JWT_SECRET=$', "JWT_SECRET=$(New-LocalSecret)"
    $settings = $settings -replace '^ADMIN_PASSWORD=$', "ADMIN_PASSWORD=$(New-LocalSecret)"
    $settings | Set-Content .env -Encoding ascii
}
docker compose up --build -d
if ($LASTEXITCODE -ne 0) { throw "Check Docker Desktop and the build logs." }
for ($attempt=0; $attempt -lt 60; $attempt++) {
    try {
        $health = Invoke-RestMethod http://127.0.0.1:3000/api/health -TimeoutSec 3
        if ($health.postgres -and $health.redis) {
            Start-Process "http://127.0.0.1:3000"
            Write-Host "Use ADMIN_EMAIL and ADMIN_PASSWORD from the local .env file."
            exit 0
        }
    } catch { }
    Start-Sleep -Seconds 2
}
throw "Check docker compose logs backend"
