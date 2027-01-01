# MegaBrained

Export a **BattleTech (HBS / Unity 7 UCU)** career or campaign directly to **MegaMek / MekHQ (`0.51.01.17+`)**.

MegaBrained consists of two decoupled tools sharing a versioned snapshot format (`hbs-export/v1`):

1. **`hbs-mod/`** — In-game ModTek mod for BattleTech (`1.9.1` retail and Unity 7 UCU). Adds an **EXPORT TO MEKHQ** button to the SimGame pause/options menu (plus optional hotkey and headless env-var trigger) to export the live `SimGameState` to `hbs-export.json` and 256×256 PNG pilot portraits.
2. **`mekhq-converter/`** — Cross-platform **Java 21** converter (`hbs2mekhq`) built with Gradle 9 and styled to MegaMek/MekHQ's 2026 coding standards. Reads `hbs-export.json` + portraits, uses MegaMek/MekHQ's own libraries to resolve stock units or build & validate custom `.mtf` refits, constructs a MekHQ campaign (`.cpnx.gz`) with lances, pilots, skills, SPAs, ATOW attributes, damage, finances, faction standings, DropShip, and portraits, verifies the output via headless MekHQ reload, and emits a detailed translation report (`translation-report.md` and `translation-report.json`).

## Repository Layout

```text
MegaBrained/
├── LICENSE                     # Dual-license overview + MegaMek & BattleTech attributions
├── LICENSE.code                # GNU General Public License v3.0 (all C# and Java code)
├── LICENSE.assets              # CC-BY-NC-SA 4.0 (mapping data, schemas, documentation)
├── .editorconfig               # Shared formatting (MekHQ Java style + C# rules)
├── schema/
│   ├── hbs-export-v1.schema.json
│   └── sample-hbs-export.json
├── docs/
│   └── MEGAMEK-STYLE-GUIDE.md  # MegaMek/MekHQ 2026 coding, Checkstyle, and Spotless standards
├── hbs-mod/                    # C# ModTek mod (GPLv3)
└── mekhq-converter/            # Java 21 Gradle converter (GPLv3 code / CC-BY-NC-SA-4.0 data)
```

## Quick Start

### 1. Export in BattleTech (`hbs-mod/`)

Install the built `MegaBrained/` mod folder into your BattleTech `Mods/` directory (requires ModTek). Load a career or campaign save, press **Esc** on the Argo to open the Options menu, and click **EXPORT TO MEKHQ** (or press the configured hotkey, default `Ctrl+Shift+E`).

Exports are written to `<ModFolder>/Exports/<CompanyName>_<Date>_<Timestamp>/` containing:
- `hbs-export.json` (`hbs-export/v1`)
- `portraits/*.png` (256×256 rendered pilot portraits)

### 2. Convert to MekHQ (`mekhq-converter/`)

Requires **Java 21+** and a local **MekHQ `0.51.01.17+`** installation:

```bash
cd mekhq-converter
./gradlew build -PmekhqDir=/path/to/MekHQ-0.51.01.17
```

Run the converter against your exported snapshot:

```bash
java -cp "build/libs/hbs2mekhq.jar:/path/to/MekHQ-0.51.01.17/MekHQ.jar:/path/to/MekHQ-0.51.01.17/MegaMek.jar:/path/to/MekHQ-0.51.01.17/MegaMekLab.jar:/path/to/MekHQ-0.51.01.17/lib/*" \
    io.github.megabrained.converter.HbsToMekHqCli \
    --input /path/to/hbs-export.json \
    --mekhq /path/to/MekHQ-0.51.01.17 \
    --out /path/to/output-dir
```

*(On Windows, use `;` instead of `:` in `-cp`, or run via `./gradlew run --args="..." -PmekhqDir=...`.)*

The output directory contains:
- `<company-slug>.cpnx.gz` — Ready to open in MekHQ `0.51.01.17+`
- `userdata/data/images/portraits/<company-slug>/` — Copy into your MegaMek user directory (`userdata/data/images/portraits/`) so portraits survive MekHQ upgrades
- `userdata/data/mekfiles/` — Any generated custom `.mtf` refit files (copy into your MegaMek user directory `userdata/data/mekfiles/`)
- `translation-report.md` and `translation-report.json` — Every mapping, approximation, fallback, and verification result

## Licensing and Attribution

- All C# and Java source code is licensed under **GNU General Public License v3.0 (GPLv3)** ([LICENSE.code](LICENSE.code)).
- Mapping data, schemas, and documentation are licensed under **CC-BY-NC-SA-4.0** ([LICENSE.assets](LICENSE.assets)), matching MegaMek/MekHQ's dual-licensing model.
- See [LICENSE](LICENSE) for full attribution to **The MegaMek Team** and intellectual property notices.
