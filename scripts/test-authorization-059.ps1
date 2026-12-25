[CmdletBinding()]
param(
    [switch]$ResetLocalDatabase,
    [string]$DatabaseUrl = "postgresql://postgres:postgres@127.0.0.1:54322/postgres"
)

$ErrorActionPreference = "Stop"
$repoRoot = (git rev-parse --show-toplevel).Trim()
if (-not $repoRoot) { throw "No se detectó raíz Git." }
Set-Location $repoRoot

if (-not $ResetLocalDatabase) {
    throw "Requiere -ResetLocalDatabase. Esto elimina y reconstruye únicamente la DB local de Supabase."
}

$uri = [Uri]$DatabaseUrl
if ($uri.Host -notin @("127.0.0.1", "localhost", "::1") -or $uri.Port -ne 54322) {
    throw "Bloqueado: DatabaseUrl debe apuntar a localhost:54322. Nunca ejecutar contra staging/producción."
}

foreach ($command in @("supabase", "psql")) {
    if (-not (Get-Command $command -ErrorAction SilentlyContinue)) {
        throw "Falta herramienta requerida: $command"
    }
}

Write-Host "Iniciando Supabase local..."
supabase start
if ($LASTEXITCODE -ne 0) { throw "supabase start falló: $LASTEXITCODE" }

Write-Host "Reconstruyendo DB local y aplicando migraciones del repositorio..."
supabase db reset
if ($LASTEXITCODE -ne 0) { throw "supabase db reset falló: $LASTEXITCODE" }

Write-Host "Ejecutando matriz P0; todos los fixtures y cambios de grants hacen ROLLBACK..."
psql $DatabaseUrl -v ON_ERROR_STOP=1 -f "supabase/tests/authorization_matrix_059.sql"
if ($LASTEXITCODE -ne 0) { throw "authorization_matrix_059.sql falló: $LASTEXITCODE" }

Write-Host "OK: migraciones locales + authorization_matrix_059.sql."
