# Copyright (C) 2026-2027 MegaBrained Contributors
# SPDX-License-Identifier: GPL-3.0-or-later

<#
.SYNOPSIS
Builds the MegaBrained mod and runs its unit tests.

.PARAMETER BattleTechManaged
The game's Managed folder (retail or UCU). Defaults to the BattleTechManaged environment variable.

.PARAMETER ModTekLib
ModTek's lib folder. Defaults to the ModTekLib environment variable.
#>
[CmdletBinding()]
param(
    [string]$BattleTechManaged = $env:BattleTechManaged,

    [string]$ModTekLib = $env:ModTekLib,

    [string]$Configuration = "Release",

    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"

# A missing or wrong folder stops the build with a message from Directory.Build.props.
& dotnet build (Join-Path $PSScriptRoot "src\MegaBrained.csproj") `
    -c $Configuration `
    "-p:BattleTechManaged=$BattleTechManaged" `
    "-p:ModTekLib=$ModTekLib"
if ($LASTEXITCODE -ne 0) {
    throw "dotnet build failed with exit code $LASTEXITCODE."
}

if (-not $SkipTests) {
    & dotnet test (Join-Path $PSScriptRoot "tests\MegaBrained.Tests\MegaBrained.Tests.csproj") -c $Configuration
    if ($LASTEXITCODE -ne 0) {
        throw "dotnet test failed with exit code $LASTEXITCODE."
    }
}
