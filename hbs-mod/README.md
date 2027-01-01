# MegaBrained HBS BattleTech Exporter (`hbs-mod`)

In-game ModTek v4 mod for *BATTLETECH* (2018) that exports the active SimGame campaign state and pilot portraits to an `hbs-export/v1` JSON snapshot for offline conversion into **MegaMek / MekHQ** (`mekhq-converter/`).

Compatible with both **Retail BattleTech 1.9.1** (Mono / `.NET Framework 4.7.2`) and **BattleTech UCU Unity 7** (CoreCLR). Read-only on `SimGameState` — never mutates saves or game data.

## Features

- **In-Game Escape / Options Menu Button**: Injects an **`EXPORT TO MEKHQ`** button directly into `SimGameOptionsMenu` at runtime (cloning an existing `HBSDOTweenButton`, zero prefab edits). Visible only in SimGame outside combat.
- **Configurable Hotkey**: Optional in-game shortcut (`Ctrl+Shift+E` by default), disabled automatically in combat and while typing in text inputs.
- **Confirmation & Completion Popups**: Uses HBS's `GenericPopupBuilder` so you can accept or customize the export folder name before running, then shows output path, exported pilot/unit/portrait counts, and any warnings when complete.
- **Async Portrait Export**: Renders procedural 3D portraits via `PortraitManager` (256×256 PNG default, with per-pilot timeout) and falls back to GPU-safe `RenderTexture` readback for stock `Sprite`/`Texture2D` icons.
- **Self-Contained `hbs-export/v1` Snapshot**: Captures live `Pilot.StatCollection` stats, company heraldry hex colors, star system location/history, DropShip & UCU loan/def metadata, all `Reputation.*` standings, `MechTechs`/`MedTechs`, `ActiveMechs`/`ReadyingMechs`, UCU `ActiveVehicles`/`ReadyingVehicles` (via reflection), CustomUnits playable vehicles, resolved `ChassisDef` & `ComponentDef` specs, stock-vs-refit `stockDiffStatus`, and `lastDropPairing`.
- **Headless / Automated Export**: Set environment variable `MEGABRAINED_EXPORT_OUT` (or `HBS_EXPORT_OUT`) to auto-export once SimGame finishes attaching, without blocking modal dialogs.

## Building

Requires the .NET 8+ SDK (targets `net472` via `Microsoft.NETFramework.ReferenceAssemblies`, compiling cleanly against both Retail 1.9.1 and UCU Unity 7 managed assemblies).

### Using `build.ps1`

```powershell
# Build against Retail BattleTech 1.9.1 (produces a net472 DLL loadable on both Retail 1.9.1 and UCU7) + run offline tests
.\build.ps1 -Target Retail

# Build directly against BattleTech UCU Unity 7 + run offline tests
.\build.ps1 -Target UCU7

# Custom installation paths
.\build.ps1 -Target Custom -BattleTechManaged "C:\Games\BATTLETECH\BattleTech_Data\Managed" -ModTekLib "C:\Games\BATTLETECH\Mods\ModTek\lib"
```

### Direct `dotnet` Commands

```powershell
# Retail 1.9.1
dotnet build src/MegaBrained.csproj -c Release `
  -p:BattleTechManaged="F:\Games\BATTLETECH\BattleTech_Data\Managed" `
  -p:ModTekLib="F:\Games\BATTLETECH\Mods\ModTek\lib"

# UCU Unity 7
dotnet build src/MegaBrained.csproj -c Release `
  -p:BattleTechManaged="F:\Games\Battletech-UCU7\Managed" `
  -p:ModTekLib="F:\Games\Battletech-UCU7\Mods\ModTek\lib"

# Offline unit tests (no BattleTech installation required)
dotnet test tests/MegaBrained.Tests/MegaBrained.Tests.csproj -c Release
```

Output DLL path: `MegaBrained/bin/MegaBrained.dll`.

## Installation

1. Build `MegaBrained/bin/MegaBrained.dll` (Retail `net472` build works on both Retail 1.9.1 and UCU Unity 7 via ModTek; for UCU7 you may also use the UCU7 build).
2. Copy the `hbs-mod/MegaBrained/` folder into your game's `Mods/` directory:
   - **Retail 1.9.1**: `<BATTLETECH>\Mods\MegaBrained\`
   - **UCU Unity 7**: `<Battletech-UCU7>\Mods\MegaBrained\`
3. Ensure the folder contains:
   - `mod.json`
   - `settings.json`
   - `bin/MegaBrained.dll`
4. Launch BattleTech via ModTek v4.

## In-Game Usage

1. Load your Campaign or Career save onto the Leopard / Argo (SimGame).
2. Open the **Escape / Options Menu** and click **`EXPORT TO MEKHQ`** — or press **`Ctrl+Shift+E`**.
3. Review or customize the folder name in the confirmation popup and click **Confirm**.
4. Wait briefly while portraits render asynchronously; a completion dialog displays the output path (by default `Mods\MegaBrained\exports\<company>-day-<n>\hbs-export.json` plus `portraits\*.png`).
5. Feed `hbs-export.json` into `mekhq-converter` (`hbs2mekhq`) to generate a MekHQ `.cpnx.gz` campaign.

## Configuration (`MegaBrained/settings.json`)

Values in `settings.json` override the defaults in `mod.json`:

| Key | Default | Description |
|---|---|---|
| `ShowOptionsMenuButton` | `true` | Injects the `EXPORT TO MEKHQ` button into the SimGame Escape/Options menu. |
| `MenuButtonLabel` | `"EXPORT TO MEKHQ"` | Display label for the injected menu button. |
| `EnableHotkey` | `true` | Enables the in-game export hotkey while in SimGame outside combat and text fields. |
| `Hotkey` | `"Ctrl+Shift+E"` | Modifier + Unity `KeyCode` combination (supports `Ctrl`, `Shift`, `Alt` + key name). |
| `ExportDirectory` | `""` | Root directory for interactive exports. Blank defaults to `<ModDirectory>/exports`. Supports environment variables. |
| `IncludeGraveyard` | `false` | When `true`, also exports deceased pilots from `SimGameState.Graveyard` with `isDeceased: true`. |
| `ExportPortraits` | `true` | Captures pilot portraits into `<export>/portraits/*.png`. |
| `PortraitSize` | `256` | Target render resolution (`64`, `128`, `256`, or `512`). |
| `PortraitTimeoutSeconds` | `5.0` | Per-pilot timeout (seconds) before falling back from `PortraitManager` to stock sprite/icon readback. |
| `DebugLogging` | `false` | Emits additional diagnostic log entries to the ModTek log. |

## Headless / Automated Export

Set either `MEGABRAINED_EXPORT_OUT` (preferred) or `HBS_EXPORT_OUT` before launching BattleTech:

- If the value ends with `.json` (e.g. `D:\exports\my-campaign\hbs-export.json`), the snapshot is written to that exact file and portraits are placed in `portraits\` beside it.
- Otherwise, the value is treated as a directory and the mod writes `<dir>\hbs-export.json` and `<dir>\portraits\*.png`.

Optional gating environment variables for automated test harnesses (e.g., AutoBench):
- `MEGABRAINED_EXPORT_AFTER_COMBAT=1` — waits until a combat mission has occurred and returned to SimGame before exporting.
- `MEGABRAINED_EXPORT_ON_ROOM=<RoomState>` — waits until `SimGameState.CurRoomState` matches (e.g., `MECH_BAY`, `BARRACKS`, `SHIP`).
- `MEGABRAINED_EXPORT_DELAY_SECONDS=<seconds>` — delays export after SimGame settles.

Once SimGame satisfies the active gates, MegaBrained performs a single non-blocking export automatically without opening modal popups.

## License & Attribution

All C# source code, MSBuild files, scripts, and tests in `hbs-mod/` are licensed under the **GNU General Public License v3.0 or later (GPLv3)** (`../LICENSE.code`).

MegaBrained is an unofficial community tool for *BATTLETECH* (Harebrained Schemes / Paradox Interactive) created under Microsoft's "Game Content Usage Rules" (<https://www.xbox.com/en-US/developers/rules>) and is not affiliated with or endorsed by Microsoft Corporation, The Topps Company, Inc., Catalyst Game Labs, Harebrained Schemes, or Paradox Interactive.
