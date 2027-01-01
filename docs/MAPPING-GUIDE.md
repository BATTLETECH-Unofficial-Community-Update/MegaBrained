# Mapping guide

BattleTech and MekHQ use different names and scales for the same things. The converter translates between them with six tables. This guide explains what each table does and how to change one, for example to support a mod.

You don't need to rebuild anything. Your own mappings go in a separate folder, in files that hold only the entries you want to add or change.

## The six tables

The built-in tables are in [`mekhq-converter/src/main/resources/maps/`](../mekhq-converter/src/main/resources/maps/). They cover the unmodded game and much of BattleTech Advanced (BTA).

| File | Translates |
|---|---|
| `units.json` | Meks, vehicles and DropShips to MegaMek units |
| `equipment.json` | Weapons, ammunition and gear to MegaMek equipment |
| `abilities.json` | Pilot abilities and traits to MekHQ special abilities |
| `skills.json` | Skill ratings from 1 to 10 to MekHQ skill levels and attributes |
| `factions.json` | Factions to MekHQ faction codes, and the reputation scale |
| `systems.json` | Star systems to MekHQ planetary systems |

## Making a custom mapping

### 1. Find what didn't map

Convert your campaign once without custom tables. Then read **Warnings & Unmapped Items** at the end of `translation-report.md`. It names the ID that had no match:

```text
- [Converter] Unmapped ability/trait 'AbilityDefMyModDeadeye' on pilot Vanguard
- [Converter] Unmapped faction reputation: MyModTaurians (raw=40)
```

Also check the **Units & Custom Unit Files** table for units that became the wrong thing. Unit IDs are in `hbs-export.json`, under `defId`, `chassisId` and `uiName`.

### 2. Find the MekHQ name

| For | Look in |
|---|---|
| Units | The unit's full name in MegaMek's unit list, such as `Centurion CN9-A` |
| Equipment | The name used in the slot list of any `.mtf` file that carries it, such as `ISERMediumLaser` |
| Special abilities | `lookupName` in `data/universe/defaultspa.xml` |
| Factions | File names in `data/universe/factions/`, such as `TC` for `TC.yml` |
| Star systems | The system's name on MekHQ's interstellar map |

The `data` folder is in your MekHQ folder.

### 3. Write the file

Make a folder anywhere, and in it a file with the same name as the built-in table. Copy the built-in file's structure, but list only your entries. This complete `abilities.json` adds one ability and leaves all the built-in ones in place:

```json
{
  "abilities": {
    "AbilityDefMyModDeadeye": {
      "policy": "map",
      "spaKey": "sniper",
      "optionGroup": "lvl3Advantages",
      "rationale": "Long-range accuracy, closest to Sniper."
    }
  }
}
```

### 4. Convert with it

- **In the window:** choose the folder under **Custom Mapping Tables (Optional)**.
- **On the command line:** add `--maps-dir <folder>`.

Then check the report again. The entry should now be listed as mapped, and its warning should be gone.

## How your file combines with the built-in table

- **Entries are merged.** An entry with a new name is added. An entry with an existing name changes only the values you list.
- **Lists are replaced.** `skipPrefixes` in `abilities.json` and `ignoreUpgradePrefixes` in `equipment.json` are lists. If you include one, it must hold every item you want, including the built-in ones.
- **Spell IDs exactly as the export does.** Upper and lower case matter in `abilities.json` and `systems.json`, and in every entry that replaces a built-in one.
- **The file must be valid JSON.** A missing comma or quote stops the conversion with an error.

## Table by table

### `units.json`

| Section | Matches the export's |
|---|---|
| `byDefId` | `defId` |
| `byChassisId` | `chassisId` |
| `byUiName` | `uiName`, the name shown in the game |
| `dropships` | The company's ship |

```json
{
  "byDefId": {
    "mechdef_mymod_AS7-X": "Atlas AS7-D"
  }
}
```

The converter tries `byDefId`, `byChassisId` and `byUiName` in that order. If none has an entry, or MegaMek has no unit by that name, it looks for a MegaMek unit with the same or a similar name. So you only need an entry where that search finds nothing or picks the wrong unit.

A Mek that matches nothing is built from scratch as a standard two-legged Mek. Map it to the closest MegaMek unit to give it the right engine, structure and armor type. If the player changed the Mek's loadout, the converter starts from the unit you mapped and puts in the exported armor, weapons and equipment.

The Argo needs no entry. The converter builds it from the ship's upgrades.

### `equipment.json`

This table is used for Meks whose loadout was changed, or that have no MegaMek match. The converter checks the sections in this order and uses the first match:

| Section | Matches |
|---|---|
| `ignoreUpgradePrefixes` | The start of an item's ID. Matching items are left out of the Mek and noted in the report |
| `byComponentDefId` | The item's whole ID |
| `byWeaponPrefix` | The start of the ID. The longest match wins |
| `byWeaponSubType` | The weapon's subtype, such as `MediumLaser` |
| `byAmmoCategory` | The ammunition's category, such as `AC10` |

```json
{
  "byWeaponPrefix": {
    "Weapon_Laser_MyModHeavyBeam": "Large Laser"
  }
}
```

`byWeaponPrefix` is usually the best place for a modded weapon, because one entry covers every quality level: `Weapon_Laser_MyModHeavyBeam_0-STOCK`, `Weapon_Laser_MyModHeavyBeam_1-Plus` and so on.

- **One unmapped item stops the whole refit.** The Mek is then imported as its stock version, and the report names the item.
- **The equipment has to fit.** It takes up as many slots as it does in MegaMek. If the location has no room, the refit fails in the same way.
- **Generic LRM and SRM ammunition can't be remapped.** The converter picks the size that fits the launchers on the Mek.
- **Heat sinks are all one kind.** If any heat sink on the Mek is a double, they all become doubles.

### `abilities.json`

Each entry under `abilities` has these fields:

| Field | Meaning |
|---|---|
| `policy` | `map` to give the pilot a special ability, or `skip` to leave it out |
| `spaKey` | The MekHQ special ability |
| `optionGroup` | The MekHQ group it belongs to. Leave it out to use `lvl3Advantages` |
| `choiceValue` | The choice, for abilities that need one. `range_master`, for example, takes a range such as `Medium` |
| `rationale` | The explanation shown in the report |
| `passive` | For skipped entries. `false` lists it for each pilot; otherwise the report lists it once with a pilot count |

`skipPrefixes` leaves out every ability whose ID starts with one of its items, unless the ability has its own entry. The built-in list covers traits that only raise a skill, because the skill rating already includes them.

### `skills.json`

MekHQ levels run the other way from tabletop target numbers: a higher level is better. For Gunnery and Piloting, the target number is 8 minus the level.

| Section | For each rating from 1 to 10 |
|---|---|
| `gunnery`, `piloting` | `mekhqLevel` is the level the pilot gets. `tabletopTarget` is only shown in the report, so keep it in step |
| `guts` | `body`, `willpower`, `edge` and `toughness` |
| `tactics` | `intelligence`, `willpower`, `tacticsLevel` and `leadershipLevel` |
| `techSkill`, `medSkill` | The level for technicians and doctors |

```json
{
  "gunnery": {
    "10": { "tabletopTarget": 0, "mekhqLevel": 8 }
  }
}
```

Guts and Tactics both set `willpower`, and the pilot gets the higher of the two. The commander always gets a Leadership level of at least 2.

### `factions.json`

`factions` maps faction IDs to MekHQ codes. `reputationScale` turns reputation, from -100 to 100, into MekHQ's regard. The built-in 0.6 gives -60 to 60.

```json
{
  "factions": {
    "MyModTaurians": "TC"
  }
}
```

A faction whose ID is already a MekHQ code needs no entry. Unmapped factions are left out. The report warns about one only if your reputation with it isn't 0.

### `systems.json`

`systems` maps a star system's ID or name to the MekHQ system. Systems with the same name in both need no entry.

```json
{
  "systems": {
    "starsystemdef_MyModWorld": "Herotitus"
  },
  "fallbackSystemId": "Galatea"
}
```

If nothing matches, the campaign starts at `fallbackSystemId` and the report says so.

## What the tables don't cover

- **Armor:** BattleTech uses five times the tabletop armor values, so the converter divides by five and rounds.
- **Damage:** armor and structure damage carry over in proportion, and destroyed components stay destroyed.
- **Personalities and backgrounds:** these come from pilot tags, and MekHQ fills in the rest.
- **Contracts:** these aren't imported.
