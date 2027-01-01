# Copyright (C) 2026-2027 MegaBrained Contributors
# SPDX-License-Identifier: GPL-3.0-or-later

[CmdletBinding()]
param(
    [ValidateSet("Retail", "UCU7", "Custom")]
    [string]$Target = "Retail",

    [string]$Configuration = "Release",

    [string]$BattleTechManaged = "",

    [string]$ModTekLib = "",

    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"

$scriptRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$modProject = Join-Path $scriptRoot "src\MegaBrained.csproj"
$testProject = Join-Path $scriptRoot "tests\MegaBrained.Tests\MegaBrained.Tests.csproj"
$expectedDll = Join-Path $scriptRoot "MegaBrained\bin\MegaBrained.dll"

if ([string]::IsNullOrWhiteSpace($BattleTechManaged)) {
    $BattleTechManaged = $env:BattleTechManaged
}
if ([string]::IsNullOrWhiteSpace($ModTekLib)) {
    $ModTekLib = $env:ModTekLib
}

if ([string]::IsNullOrWhiteSpace($BattleTechManaged) -or [string]::IsNullOrWhiteSpace($ModTekLib)) {
    switch ($Target) {
        "Retail" {
            if ([string]::IsNullOrWhiteSpace($BattleTechManaged)) {
                $BattleTechManaged = "F:\Games\BATTLETECH\BattleTech_Data\Managed"
            }
            if ([string]::IsNullOrWhiteSpace($ModTekLib)) {
                $ModTekLib = "F:\Games\BATTLETECH\Mods\ModTek\lib"
            }
        }
        "UCU7" {
            if ([string]::IsNullOrWhiteSpace($BattleTechManaged)) {
                $BattleTechManaged = "F:\Games\Battletech-UCU7\Managed"
            }
            if ([string]::IsNullOrWhiteSpace($ModTekLib)) {
                $ModTekLib = "F:\Games\Battletech-UCU7\Mods\ModTek\lib"
            }
        }
        "Custom" {
            # Already checked environment variables above.
        }
    }
}

Write-Host "Building MegaBrained ($Target / $Configuration)..."
Write-Host "  BattleTechManaged = $BattleTechManaged"
Write-Host "  ModTekLib         = $ModTekLib"

& dotnet build $modProject `
    -c $Configuration `
    "-p:BattleTechManaged=$BattleTechManaged" `
    "-p:ModTekLib=$ModTekLib"

if ($LASTEXITCODE -ne 0) {
    throw "dotnet build failed with exit code $LASTEXITCODE."
}

if (-not (Test-Path $expectedDll)) {
    throw "Expected output DLL was not produced: $expectedDll"
}

$dllInfo = Get-Item $expectedDll
Write-Host "Built: $($dllInfo.FullName) ($($dllInfo.Length) bytes)"

if (-not $SkipTests) {
    Write-Host "Running offline unit tests..."
    & dotnet test $testProject -c $Configuration
    if ($LASTEXITCODE -ne 0) {
        throw "dotnet test failed with exit code $LASTEXITCODE."
    }
}

Write-Host "MegaBrained build completed cleanly."
