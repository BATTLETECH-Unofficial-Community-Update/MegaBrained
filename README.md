# MegaBrained

Export a **BattleTech (HBS / Unity 7 UCU)** career or campaign directly to **MegaMek / MekHQ (`0.51.01.17+`)**.

MegaBrained consists of two decoupled tools sharing a versioned snapshot format (`hbs-export/v1`):

1. **`hbs-mod/`** — In-game ModTek mod for BattleTech (`1.9.1` retail and Unity 7 UCU). Adds an **EXPORT TO MEKHQ** button to the SimGame pause/options menu (plus optional hotkey and headless env-var trigger) to export the live `SimGameState` to `hbs-export.json` and 256×256 PNG pilot portraits.
2. **`mekhq-converter/`** — Cross-platform **Java 21** desktop GUI + CLI converter (`hbs2mekhq`) built with Gradle 9 and styled to MegaMek/MekHQ's 2026 coding standards. Launching with no arguments opens a FlatLaf Swing GUI (file pickers, live progress, embedded translation report viewer, and one-click folder open); passing CLI flags runs headless for automation. Reads `hbs-export.json` + portraits, uses MegaMek/MekHQ's own libraries to resolve stock units (including Vanilla, Clan OmniMeks, Battle Armor, and BTA vehicles) or build & validate custom `.mtf` refits, leverages MekHQ's built-in `MultiCrewAssembler` and `SupportPersonnelGenerator` to fill in missing ship/vehicle crews and company support staff, constructs a MekHQ campaign (`.cpnx.gz`), verifies the output via headless MekHQ reload, and emits a detailed translation report (`translation-report.md` and `translation-report.json`).

## Repository Layout

```text
MegaBrained/
├── LICENSE                     # Dual-license overview + MegaMek & BattleTech attributions
├── LICENSE.code                # GNU General Public License v3.0 (all C# and Java code)
├── LICENSE.assets              # CC-BY-NC-SA 4.0 (mapping data, schemas, documentation)
├── ai-disclosure.json          # AI disclosure manifest (code generated only)
├── .editorconfig               # Shared formatting (MekHQ Java style + C# rules)
├── schema/
│   ├── hbs-export-v1.schema.json
│   └── sample-hbs-export.json
├── docs/
│   ├── MEGAMEK-STYLE-GUIDE.md  # MegaMek/MekHQ 2026 coding, Checkstyle, and Spotless standards
│   └── ai-disclosure.svg       # Rendered AI disclosure card
├── hbs-mod/                    # C# ModTek mod (GPLv3)
└── mekhq-converter/            # Java 21 Gradle converter (GPLv3 code / CC-BY-NC-SA-4.0 data)
```

## Quick Start

### 1. Export in BattleTech (`hbs-mod/`)

Install the built `MegaBrained/` mod folder into your BattleTech `Mods/` directory (requires ModTek). Load a career or campaign save, press **Esc** on the Argo to open the Options menu, and click **EXPORT TO MEKHQ** (or press the configured hotkey, default `Ctrl+Shift+E`).

Exports are written to `<ModFolder>/exports/<company-slug>-day-<n>/` containing:
- `hbs-export.json` (`hbs-export/v1`)
- `portraits/*.png` (256×256 rendered pilot portraits)

### 2. Convert to MekHQ (`mekhq-converter/`)

Requires **Java 21+** (same as MekHQ `0.51.01+`) and a local **MekHQ `0.51.01.17+`** installation:

```bash
cd mekhq-converter
./gradlew check spotlessCheck packagePortable -PmekhqDir=/path/to/MekHQ-0.51.01.17
```

This builds single-file portable executables (zero `.cfg`, zero `app/`/`lib/` sibling folders, zero `.bat` scripts — drop directly into your MekHQ folder or anywhere else and double-click):
- **Windows (single-file Launch4j `.exe`, matching `MekHQ.exe`):** `mekhq-converter/build/portable/MegaBrainedConverter.exe`
- **Cross-platform (macOS / Linux / Windows single-file JAR):** `mekhq-converter/build/portable/MegaBrainedConverter.jar` (`java -jar MegaBrainedConverter.jar`)
- *(Optional self-contained bundle with embedded JRE 21 for macOS `.app` / Linux / Windows via JDK 21 `jpackage`: `./gradlew packageApp packageAppZip`.)*

Double-click `MegaBrainedConverter.exe` (when placed inside your MekHQ folder, it auto-detects that MekHQ installation automatically), pick your `hbs-export.json`, and click **Convert Campaign**.

Or run the **Headless CLI** directly for automation:

```bash
java -Xmx2g \
    --add-opens java.base/java.util=ALL-UNNAMED \
    --add-opens java.base/java.util.concurrent=ALL-UNNAMED \
    -Djava.awt.headless=true \
    -jar build/portable/MegaBrainedConverter.jar \
    --input /path/to/hbs-export.json \
    --mekhq /path/to/MekHQ-0.51.01.17 \
    --out /path/to/output-dir
```

*(On Windows, you can also pass CLI flags directly to `MegaBrainedConverter.exe`.)*

The output directory contains:
- `<company-slug>.cpnx.gz` — Ready to open in MekHQ `0.51.01.17+`
- `userdata/data/images/portraits/<company-slug>/` — Copy into your MegaMek user directory (`userdata/data/images/portraits/`) so portraits survive MekHQ upgrades
- `userdata/data/mekfiles/` — Any generated custom `.mtf` refit files (copy into your MegaMek user directory `userdata/data/mekfiles/`)
- `translation-report.md` and `translation-report.json` — Every mapping, approximation, fallback, and verification result

## Automated Releases & CI/CD

GitHub Actions workflows live under `.github/workflows/`:
- **Build & Verify (`build.yml`):** Runs on every push to `main` and every pull request — executes C# xUnit tests (`hbs-mod`), compile-checks Retail 1.9.1 & UCU 7 builds when org managed-reference packages are accessible, runs Java 21 Checkstyle/Spotless/JUnit 6 tests against MekHQ `0.51.01.17`, builds `MegaBrainedConverter.exe` and `MegaBrainedConverter.jar`, and smoke-tests both on Windows (isolated single-file `.exe`) and Linux (single-file `.jar`).
- **Release (`release.yml`):** Triggered automatically on any pushed `v*` tag (e.g., `git tag v0.1.0 && git push origin v0.1.0`) or via manual `workflow_dispatch` dry-run — builds all artifacts stamped with the tag version, generates `SHA256SUMS.txt`, attests build provenance, and publishes a GitHub Release with `MegaBrainedConverter.exe`, `MegaBrainedConverter.jar`, `MegaBrained-HBS-Mod-<version>.zip`, and `SHA256SUMS.txt`.

## AI Disclosure

![AI disclosure: Art & 3D not involved, Writing not involved, Voices not involved, Music & SFX not involved, Code & Data Generated.](docs/ai-disclosure.svg)

- **Code & Data (Generated):** C# HBS BattleTech exporter mod, Java MekHQ converter, JSON mapping tables, and tests written with AI under human direction and review.

## Licensing and Attribution

- All C# and Java source code is licensed under **GNU General Public License v3.0 (GPLv3)** ([LICENSE.code](LICENSE.code)).
- Mapping data, schemas, and documentation are licensed under **CC-BY-NC-SA-4.0** ([LICENSE.assets](LICENSE.assets)), matching MegaMek/MekHQ's dual-licensing model.
- See [LICENSE](LICENSE) for full attribution to **The MegaMek Team** and intellectual property notices.
