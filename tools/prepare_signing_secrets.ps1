# Готовит секреты GitHub из СУЩЕСТВУЮЩЕГО ключа «Твой старт» (tvoystart-release.jks, создан 23.11.2026).
# Новый ключ НЕ создаётся: RuStore примет обновления ru.tvoystart только с этим ключом.
# Результат — папка «ключ подписи» рядом с папкой проекта (в репозиторий не попадает):
#   tvoystart-release.jks          — копия ключа;
#   ПАРОЛЬ_КЛЮЧА.txt               — копия памятки с паролем;
#   SIGNING_KEYSTORE_BASE64.txt    — ключ в текстовом виде для секрета GitHub;
#   SIGNING_STORE_PASSWORD.txt     — пароль для секрета GitHub.
param(
    [string]$KeyDir = (Join-Path $env:USERPROFILE 'Downloads\TvoyStart_RuStore\КЛЮЧ_хранить_в_секрете'),
    [string]$OutDir = (Join-Path $PSScriptRoot '..\..\ключ подписи')
)
$ErrorActionPreference = 'Stop'

$jks = Join-Path $KeyDir 'tvoystart-release.jks'
$note = Join-Path $KeyDir 'ПАРОЛЬ_КЛЮЧА.txt'
if (-not (Test-Path $jks)) { throw "Не найден ключ: $jks" }

New-Item -ItemType Directory -Force $OutDir | Out-Null
$OutDir = (Resolve-Path $OutDir).Path
Copy-Item $jks, $note $OutDir -Force

$line = Get-Content $note -Encoding UTF8 | Where-Object { $_ -match '^\s*Пароль' } | Select-Object -First 1
if (-not $line) { throw "В $note нет строки с паролем" }
$pw = ($line -split '[:：]', 2)[1].Trim()

[IO.File]::WriteAllText((Join-Path $OutDir 'SIGNING_KEYSTORE_BASE64.txt'), [Convert]::ToBase64String([IO.File]::ReadAllBytes($jks)))
[IO.File]::WriteAllText((Join-Path $OutDir 'SIGNING_STORE_PASSWORD.txt'), $pw)

Write-Host "Готово. Файлы для секретов GitHub — в папке:" -ForegroundColor Green
Write-Host "  $OutDir"
Write-Host 'Сохраните копию папки на флешку или в облако. Никому не пересылайте пароль и ключ.'
