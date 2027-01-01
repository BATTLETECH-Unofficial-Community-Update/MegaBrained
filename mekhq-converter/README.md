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

## Building & Testing

```powershell
# Point Gradle at your local MekHQ install via -PmekhqDir or MEKHQ_HOME
.\gradlew.bat check spotlessCheck jar -PmekhqDir=F:/Games/MegaMekCampaign/MekHQ-0.51.01.17
```

## Running the Desktop GUI

```powershell
# Option 1: Gradle run (no args opens the GUI)
.\gradlew.bat run -PmekhqDir=F:/Games/MegaMekCampaign/MekHQ-0.51.01.17

# Option 2: Double-click or invoke the launcher script (set MEKHQ_HOME first or pick folder in GUI)
$env:MEKHQ_HOME = "F:\Games\MegaMekCampaign\MekHQ-0.51.01.17"
.\scripts\megabrained-converter.bat
```

On Linux / macOS:
```bash
export MEKHQ_HOME=/path/to/MekHQ-0.51.01.17
./scripts/megabrained-converter.sh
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
