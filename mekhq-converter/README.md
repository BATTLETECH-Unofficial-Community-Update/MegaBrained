# MegaBrained MekHQ Campaign Converter (`hbs2mekhq`)

Converts an HBS BattleTech `hbs-export/v1` campaign snapshot (`hbs-export.json` + rendered portraits) into a valid **MekHQ `0.51.01`** `.cpnx.gz` campaign save using MegaMek and MekHQ's native Java APIs, complete with custom `.mtf` refits, proportional battle damage, lance formations, pilot portraits, MekHQ built-in support staff & ship crew fill-in, and automated headless reload verification.

## Features

- **Desktop Swing GUI & Headless CLI:** Running with no arguments (or `--gui`) opens the FlatLaf Swing GUI with file pickers, MekHQ install validation, persistent preferences, background execution, and an embedded Translation Report viewer. Passing CLI flags (`--input`, `--mekhq`, `--out`, etc.) runs headlessly.
- **Native MekHQ `0.51.01` APIs:** Constructs a real `mekhq.campaign.Campaign` object (`CampaignFactory`, `PlayerForce`, `Formation`, `Finances`, `FactionStandings`, `Systems`, `Factions`, `MekSummaryCache`, `MekFileParser`, `Campaign.writeToXML`).
- **MekHQ Generator Fill-In:** Uses MekHQ's built-in `MultiCrewAssembler` and `SupportPersonnelGenerator` to populate DropShip vessel crews, uncrewed/partially-crewed multi-crew vehicles, shortfall technicians/doctors/administrators, astech/medic pools, and unit maintenance tech assignments without overwriting HBS-imported personnel (toggleable via GUI checkbox or `--no-fill-support-staff`).
- **Custom Refit `.mtf` Generation & Validation:** Converts HBS 5x armor values to tabletop scale, maps weapons/ammo/heat sinks/jump jets via `maps/equipment.json`, writes `<out>/userdata/data/mekfiles/*.mtf`, validates via MegaMek's `MekFileParser`, and falls back cleanly to stock on failure with full reporting.
- **Data-Driven Mapping Tables:** All mappings live under `src/main/resources/maps/*.json` (`skills.json`, `abilities.json`, `factions.json`, `units.json`, `equipment.json`, `systems.json`) and can be selectively overridden with `--maps-dir`.
- **Headless Reload Verification:** Re-loads the written `.cpnx.gz` via `CampaignFactory` by default (`--no-verify` to skip) and writes `translation-report.md` and `translation-report.json`.

## Requirements

- **Java 21** (Eclipse Temurin / Adoptium JDK 21)
- A local **MekHQ `0.51.01.x`** installation (`MekHQ.jar`, `MegaMek.jar`, `MegaMekLab.jar`, `lib/`, `data/`)

## Building & Packaging the Native Desktop App

```powershell
# Run Checkstyle, Spotless, JUnit 6 tests, and package the self-contained native executable
.\gradlew.bat check spotlessCheck packageApp packageAppZip -PmekhqDir=F:/Games/MegaMekCampaign/MekHQ-0.51.01.17
```

`packageApp` uses JDK 21's `jlink` + `jpackage` to produce a standalone native GUI executable (no `.bat`/`.sh` script, no console window, bundled Java 21 runtime + FlatLaf Dark, runs from any directory before MekHQ is selected):
- **Windows:** `build\dist\MegaBrainedConverter\MegaBrainedConverter.exe`
- **macOS:** `build\dist\MegaBrainedConverter.app`
- **Linux:** `build/dist/MegaBrainedConverter/bin/MegaBrainedConverter`
- **Distributable archive (`packageAppZip`):** `build/distributions/MegaBrainedConverter-<os>-<version>.zip`

## Running the Desktop GUI

Double-click **`MegaBrainedConverter.exe`** (Windows), **`MegaBrainedConverter.app`** (macOS), or **`MegaBrainedConverter`** (Linux). Select your `hbs-export.json` and your local MekHQ install folder inside the GUI (auto-detected if `MEKHQ_HOME` is set or previously saved), then click **Convert Campaign**.

For development builds, you can also run directly via Gradle:
```powershell
.\gradlew.bat run -PmekhqDir=F:/Games/MegaMekCampaign/MekHQ-0.51.01.17
```

## Running the Headless CLI

```powershell
java -Xmx2g `
  --add-opens java.base/java.util=ALL-UNNAMED `
  --add-opens java.base/java.util.concurrent=ALL-UNNAMED `
  -Djava.awt.headless=true `
  -cp "build/libs/hbs2mekhq.jar;F:/Games/MegaMekCampaign/MekHQ-0.51.01.17/MekHQ.jar" `
  io.github.megabrained.converter.HbsToMekHqCli `
  --input ..\schema\sample-hbs-export.json `
  --mekhq F:\Games\MegaMekCampaign\MekHQ-0.51.01.17 `
  --out build\smoke-out
```

When invoked from outside the MekHQ installation folder, the CLI automatically runs the conversion step with working directory set to `--mekhq` so MekHQ's relative `data/` paths always resolve cleanly.

## Licensing & Attribution

- **Source Code (`src/main/java/`, `src/test/java/`):** GNU General Public License v3.0 or later (`GPL-3.0-or-later`).
- **Mapping Tables & Documentation (`src/main/resources/maps/`, `README.md`):** Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International (`CC-BY-NC-SA-4.0`).
- Integrates with **MegaMek** and **MekHQ** (https://megamek.org), Copyright (C) The MegaMek Team (GPLv3), and reads exports from BattleTech by Harebrained Schemes / Paradox Interactive.
