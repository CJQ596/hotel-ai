# For a new installation only. Reuse existing encryption keys when upgrading.
$ErrorActionPreference = 'Stop'
$server = Join-Path $PSScriptRoot '../hotel-server'
$config = Join-Path $server 'config/application-local.yml'
if (Test-Path -LiteralPath $config) {
    Write-Output 'Local configuration already exists. No files changed.'
    return
}
$legacy = Join-Path $server 'src/main/resources/application-local.yml'
if (Test-Path -LiteralPath $legacy) {
    throw 'Existing keys found. Copy application-local.yml to hotel-server/config and review the demo settings.'
}
function New-HotelSecret([int]$Length) {
    $bytes = New-Object byte[] $Length
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [Convert]::ToBase64String($bytes)
}
$password = Read-Host 'MySQL password' -AsSecureString
$plain = [Net.NetworkCredential]::new('', $password).Password
$template = Get-Content -Raw -Encoding UTF8 (Join-Path $server 'src/main/resources/application-local.example.yml')
$template = $template.Replace('${JWT_SECRET}', (New-HotelSecret 48))
$template = $template.Replace('${AES_KEY}', (New-HotelSecret 16))
$template = $template.Replace('${AES_IV}', (New-HotelSecret 16))
$template = $template.Replace('${DB_PASSWORD}', ("'" + $plain.Replace("'", "''") + "'"))
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $config) | Out-Null
[IO.File]::WriteAllText([IO.Path]::GetFullPath($config), $template, [Text.UTF8Encoding]::new($false))
Write-Output 'Created hotel-server/config/application-local.yml. Keep it private.'
