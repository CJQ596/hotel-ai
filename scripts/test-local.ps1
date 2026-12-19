# Run from PowerShell with DB_PASSWORD set, or enter it at the prompt.
$ErrorActionPreference = 'Stop'
$original = $env:DB_PASSWORD
$oldMysql = $env:MYSQL_PWD
$previousSchema = $env:HOTEL_TEST_SCHEMA
$schema = 'hotel_test_' + [guid]::NewGuid().ToString('N')
$created = $false
Push-Location (Join-Path $PSScriptRoot '..')
try {
    if (!$env:DB_PASSWORD) {
        $secure = Read-Host 'Local MySQL root password' -AsSecureString
        $env:DB_PASSWORD = [Net.NetworkCredential]::new('', $secure).Password
    }
    $env:MYSQL_PWD = $env:DB_PASSWORD
    mysql --host=localhost --port=3306 --user=root --execute="CREATE DATABASE $schema CHARACTER SET utf8mb4"
    if ($LASTEXITCODE) { throw 'Failed to create temporary schema' }
    $created = $true
    $env:HOTEL_TEST_SCHEMA = $schema
    mvn -pl hotel-server test '-Dtest=*Test,*IT'
    if ($LASTEXITCODE) { throw 'Tests failed' }
} finally {
    if ($created) {
        mysql --host=localhost --port=3306 --user=root --execute="DROP DATABASE $schema"
        if ($LASTEXITCODE) { Write-Warning "Check temporary schema $schema" }
    }
    $env:HOTEL_TEST_SCHEMA = $previousSchema
    $env:MYSQL_PWD = $oldMysql
    $env:DB_PASSWORD = $original
    Pop-Location
}
