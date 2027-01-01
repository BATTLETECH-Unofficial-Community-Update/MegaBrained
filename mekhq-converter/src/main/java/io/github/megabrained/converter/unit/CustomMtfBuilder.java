/*
 * Copyright (C) 2026-2027 MegaBrained Contributors. All Rights Reserved.
 *
 * This file is part of MegaBrained, a BattleTech campaign exporter targeting
 * MegaMek and MekHQ (https://megamek.org). MegaMek and MekHQ are
 * Copyright (C) The MegaMek Team and licensed under GPLv3.
 *
 * MegaBrained is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MegaBrained is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: MegaBrained is a community project creating free software for the
 * BattleTech community and integrating with MegaMek/MekHQ.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MegaBrained was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package io.github.megabrained.converter.unit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.megabrained.converter.mapping.MappingTables;
import io.github.megabrained.converter.model.UnitInfo;
import jakarta.annotation.Nullable;
import megamek.common.CriticalSlot;
import megamek.common.TechConstants;
import megamek.common.equipment.Engine;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.WeaponType;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.MekFileParser;
import megamek.common.loaders.MtfFile;
import megamek.common.units.BipedMek;
import megamek.common.units.Mek;
import megamek.common.verifier.TestMek;
import megamek.common.verifier.TestXMLOption;
import megamek.logging.MMLogger;

/**
 * Generates and parser-validates MegaMek {@code .mtf} files for refitted or custom HBS BattleMeks.
 *
 * <p>The file starts as MegaMek's own {@link Mek#getMtf()} text for the stock Mek, so its leg layout, tech base, engine,
 * structure, armor type, cockpit, gyro and quirks carry over. Only what the player can change in HBS is replaced: armor
 * points, heat sinks, jump jets, and the weapons and equipment in the critical slots.</p>
 */
public final class CustomMtfBuilder {
    private static final MMLogger LOGGER = MMLogger.create(CustomMtfBuilder.class);

    private static final int MAX_HEAD_ARMOR = 9;
    private static final int MTF_ROWS_PER_LOCATION = 12;
    private static final int ENGINE_BASE_HEATSINKS = 10;

    private static final int[] HBS_WALK_THRESHOLDS = { 95, 120, 145, 170, 195, 220 };
    private static final int[] HBS_WALK_MPS = { 3, 4, 5, 6, 7, 8 };

    private static final int[] SPILL_ORDER = {
        Mek.LOC_LEFT_TORSO,
        Mek.LOC_RIGHT_TORSO,
        Mek.LOC_LEFT_LEG,
        Mek.LOC_RIGHT_LEG,
        Mek.LOC_LEFT_ARM,
        Mek.LOC_RIGHT_ARM,
        Mek.LOC_CENTER_TORSO,
        Mek.LOC_HEAD
    };

    // Facts about the stock variant, or equipment that the HBS inventory replaces
    private static final Set<String> STOCK_ONLY_LINES = Set.of(
          MtfFile.REFIT_FROM_UUID,
          MtfFile.MUL_ID,
          MtfFile.PUBLISHED,
          MtfFile.WEAPON_QUIRK,
          MtfFile.NO_CRIT,
          MtfFile.AVAILABILITY,
          MtfFile.MISSION_ROLES);

    private static final Pattern MECH_ENGINEER_ENGINE =
          Pattern.compile("^emod_engine_\\D*(\\d+)", Pattern.CASE_INSENSITIVE);

    private static final String SINGLE_HEAT_SINK = "Heat Sink";
    private static final String IS_DOUBLE_HEAT_SINK = "ISDoubleHeatSink";
    private static final String CLAN_DOUBLE_HEAT_SINK = "CLDoubleHeatSink";

    private final MappingTables.EquipmentMapTable equipmentTable;

    /**
     * Creates a custom MTF builder using the provided equipment mapping table.
     *
     * @param equipmentTable loaded equipment mapping table
     */
    public CustomMtfBuilder(MappingTables.EquipmentMapTable equipmentTable) {
        this.equipmentTable = Objects.requireNonNull(equipmentTable, "equipmentTable");
    }

    /**
     * Generates, writes, and parser-validates a custom {@code .mtf} file for a refitted or custom HBS BattleMek.
     *
     * @param unit              exported HBS unit
     * @param stockMek          matched stock MegaMek {@link Mek} skeleton, or {@code null} for fully custom chassis
     * @param outputUserDataDir staged {@code <out>/userdata} directory
     * @param externalUserDir   optional MegaMek {@code --user-dir} directory, or {@code null}
     * @param campaignYear      campaign year for MTF era metadata
     *
     * @return build result containing either the validated custom {@link Mek} entity or exact failure diagnostics
     */
    public BuildResult buildAndValidate(
          UnitInfo unit,
          @Nullable Mek stockMek,
          Path outputUserDataDir,
          @Nullable Path externalUserDir,
          int campaignYear) {
        List<String> notes = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Mek base = (stockMek != null) ? stockMek : createBlankMek(unit, campaignYear);

        boolean useDoubleHeatSinks = hasDoubleHeatSinks(unit.inventory());
        String heatSinkName = SINGLE_HEAT_SINK;
        if (useDoubleHeatSinks) {
            heatSinkName = base.isClan() ? CLAN_DOUBLE_HEAT_SINK : IS_DOUBLE_HEAT_SINK;
        }
        String dominantLrmAmmo = detectDominantMissileAmmo(unit.inventory(), true);
        String dominantSrmAmmo = detectDominantMissileAmmo(unit.inventory(), false);

        Map<Integer, List<String>> slotsByLoc = systemSlots(base);
        List<String> weaponLines = new ArrayList<>();
        int jumpJetCount = 0;
        int mountedHeatSinkCount = 0;
        // MegaMek has no introductory rules level for Clan units
        int rulesLevel = (useDoubleHeatSinks || base.isClan()) ? 2 : 1;

        for (UnitInfo.InventoryItem item : unit.inventory()) {
            if (isIgnoredUpgrade(item.componentDefId())) {
                notes.add("Skipped HBS upgrade '" + item.componentDefId() + "' (no direct tabletop slot)");
                continue;
            }

            String equipmentName = resolveEquipmentName(item, dominantLrmAmmo, dominantSrmAmmo);
            if (equipmentName == null) {
                return BuildResult.failure("Unmapped equipment '" + item.componentDefId() + "' ("
                      + item.componentDefType() + ") in " + item.mountedLocation(), notes);
            }
            boolean isHeatSink = "HeatSink".equalsIgnoreCase(item.componentDefType())
                  || SINGLE_HEAT_SINK.equalsIgnoreCase(equipmentName)
                  || IS_DOUBLE_HEAT_SINK.equalsIgnoreCase(equipmentName);
            if (isHeatSink) {
                mountedHeatSinkCount++;
                equipmentName = heatSinkName;
            } else if ("JumpJet".equalsIgnoreCase(item.componentDefType())) {
                jumpJetCount++;
            }

            EquipmentType equipment = EquipmentType.get(equipmentName);
            if (equipment == null) {
                return BuildResult.failure("MegaMek has no equipment named '" + equipmentName + "' (from '"
                      + item.componentDefId() + "')", notes);
            }
            int location = mapHbsLocation(item.mountedLocation());
            if (location < 0) {
                return BuildResult.failure("Unknown HBS mounted location '" + item.mountedLocation() + "'", notes);
            }

            int slotsNeeded = Math.max(1, equipment.getNumCriticalSlots(base));
            boolean placed = placeInLocation(base, slotsByLoc, location, equipmentName, slotsNeeded)
                  || (isHeatSink && placeAnywhere(base, slotsByLoc, equipmentName, slotsNeeded));
            if (!placed) {
                return BuildResult.failure("No room for '" + equipmentName + "' (" + slotsNeeded + " slots) in "
                      + base.getLocationName(location), notes);
            }
            if (equipment instanceof WeaponType) {
                weaponLines.add(equipment.getName() + ", " + base.getLocationName(location));
                if (equipment.getTechLevel(base.getYear()) > 1) {
                    rulesLevel = 2;
                }
            }
        }

        // The engine holds rating / 25 heat sinks (10 at most). The rest of the free base heat sinks need slots.
        int totalHeatSinks = ENGINE_BASE_HEATSINKS + mountedHeatSinkCount;
        int engineHeatSinks = Math.min(ENGINE_BASE_HEATSINKS, base.getEngine().getRating() / 25);
        int heatSinkSlots = EquipmentType.get(heatSinkName).getNumCriticalSlots(base);
        for (int i = engineHeatSinks; i < ENGINE_BASE_HEATSINKS; i++) {
            if (!placeAnywhere(base, slotsByLoc, heatSinkName, heatSinkSlots)) {
                return BuildResult.failure("No room for the heat sinks that don't fit in the engine", notes);
            }
        }

        boolean keepsStockMaterials = placeStructureAndArmorSlots(base, slotsByLoc);
        if (!keepsStockMaterials) {
            warnings.add("No room for the stock structure or armor slots; built with standard structure and armor");
        }

        Map<String, String> changedLines = new HashMap<>(armorLines(unit, base));
        changedLines.put(MtfFile.GENERATOR, "MegaBrained hbs2mekhq");
        changedLines.put(MtfFile.SOURCE, "MegaBrained HBS BattleTech Export");
        changedLines.put(MtfFile.MYOMER, "Standard");
        changedLines.put(MtfFile.JUMP_MP, String.valueOf(jumpJetCount));
        changedLines.put(MtfFile.HEAT_SINKS, totalHeatSinks + " " + heatSinkTypeName(heatSinkName));
        if (!keepsStockMaterials) {
            changedLines.put(MtfFile.STRUCTURE, "Standard");
            changedLines.put(MtfFile.ARMOR, "Standard");
        }

        try {
            return writeAndValidate(unit, base, changedLines, rulesLevel, weaponLines, slotsByLoc,
                  outputUserDataDir, externalUserDir, notes, warnings);
        } catch (IOException ex) {
            return BuildResult.failure("I/O error writing custom MTF: " + ex.getMessage(), notes);
        }
    }

    private static BuildResult writeAndValidate(
          UnitInfo unit,
          Mek base,
          Map<String, String> changedLines,
          int rulesLevel,
          List<String> weaponLines,
          Map<Integer, List<String>> slotsByLoc,
          Path outputUserDataDir,
          @Nullable Path externalUserDir,
          List<String> notes,
          List<String> warnings) throws IOException {
        Path mekfilesDir = outputUserDataDir.resolve("data").resolve("mekfiles");
        Path externalMekfilesDir = (externalUserDir == null)
              ? null : externalUserDir.resolve("data").resolve("mekfiles");

        // An earlier conversion's campaign loads its refits from these files, so a different refit gets a new name
        String fileName;
        String mtfText;
        int revision = 1;
        do {
            String model = base.getModel() + " (HBS-" + shortUnitTag(unit.guid(), unit.baySlot())
                  + ((revision == 1) ? "" : ("." + revision)) + ")";
            String fullName = base.getChassis() + " " + model;
            changedLines.put(MtfFile.MODEL, model);
            changedLines.put(MtfFile.UUID,
                  UUID.nameUUIDFromBytes(fullName.getBytes(StandardCharsets.UTF_8)).toString());
            fileName = sanitizeMtfFilename(fullName) + ".mtf";
            mtfText = renderMtf(base, changedLines, rulesLevel, weaponLines, slotsByLoc);
            revision++;
        } while (holdsOtherUnit(mekfilesDir.resolve(fileName), mtfText)
              || ((externalMekfilesDir != null)
                    && holdsOtherUnit(externalMekfilesDir.resolve(fileName), mtfText)));

        Files.createDirectories(mekfilesDir);
        Path mtfPath = mekfilesDir.resolve(fileName);
        Files.writeString(mtfPath, mtfText);

        Mek parsedMek;
        try {
            parsedMek = (Mek) new MekFileParser(mtfPath.toFile()).getEntity();
        } catch (EntityLoadingException ex) {
            Files.delete(mtfPath);
            return BuildResult.failure(
                  "MekFileParser rejected generated MTF '" + fileName + "': " + ex.getMessage(), notes);
        }

        double weight = new TestMek(parsedMek, new TestXMLOption(), null).calculateWeight();
        if (weight > parsedMek.getWeight()) {
            warnings.add(String.format(Locale.ROOT,
                  "Weighs %.1f tons by tabletop rules, over its %.0f-ton limit", weight, parsedMek.getWeight()));
        }

        if (externalMekfilesDir != null) {
            Files.createDirectories(externalMekfilesDir);
            Files.writeString(externalMekfilesDir.resolve(fileName), mtfText);
        }
        LOGGER.info("Generated and validated custom MTF '{}' ({} weapons)", fileName, weaponLines.size());
        return BuildResult.success(parsedMek, mtfPath, fileName, notes, warnings);
    }

    private static boolean holdsOtherUnit(Path file, String mtfText) throws IOException {
        return Files.exists(file) && !Files.readString(file).equals(mtfText);
    }

    /**
     * Maps an HBS equipment item to its verified MegaMek MTF internal name, or {@code null} if unmapped.
     *
     * @param item            HBS inventory item
     * @param dominantLrmAmmo ammo internal name matching the unit's LRM launcher size
     * @param dominantSrmAmmo ammo internal name matching the unit's SRM launcher size
     *
     * @return MegaMek equipment internal name, or {@code null}
     */
    public @Nullable String resolveEquipmentName(
          UnitInfo.InventoryItem item, String dominantLrmAmmo, String dominantSrmAmmo) {
        String defId = item.componentDefId();
        if (defId != null) {
            // Contextual generic LRM / SRM ammo mapping
            if ("Ammo_AmmunitionBox_Generic_LRM".equalsIgnoreCase(defId)) {
                return dominantLrmAmmo;
            }
            if ("Ammo_AmmunitionBox_Generic_SRM".equalsIgnoreCase(defId)) {
                return dominantSrmAmmo;
            }

            String exact = lookupIgnoreCase(equipmentTable.byComponentDefId(), defId);
            if (exact != null) {
                return exact;
            }

            // Strip HBS quality suffix (e.g., Weapon_Laser_MediumLaser_2-Magna -> Weapon_Laser_MediumLaser)
            String prefixMatch = matchByPrefix(equipmentTable.byWeaponPrefix(), defId);
            if (prefixMatch != null) {
                return prefixMatch;
            }
        }

        if ((item.weaponSubType() != null) && !item.weaponSubType().isBlank()) {
            String bySub = lookupIgnoreCase(equipmentTable.byWeaponSubType(), item.weaponSubType());
            if (bySub != null) {
                return bySub;
            }
        }

        if ("AmmunitionBox".equalsIgnoreCase(item.componentDefType()) && (item.ammoCategoryId() != null)) {
            if ("LRM".equalsIgnoreCase(item.ammoCategoryId())) {
                return dominantLrmAmmo;
            }
            if ("SRM".equalsIgnoreCase(item.ammoCategoryId())) {
                return dominantSrmAmmo;
            }
            return lookupIgnoreCase(equipmentTable.byAmmoCategory(), item.ammoCategoryId());
        }

        return null;
    }

    /**
     * Converts HBS 5x armor points to tabletop points.
     *
     * @param hbsArmor HBS armor value
     *
     * @return tabletop armor points ({@code Math.round(hbsArmor / 5.0)})
     */
    public static int convertHbsArmorToTabletop(double hbsArmor) {
        if (hbsArmor <= 0.0) {
            return 0;
        }
        return (int) Math.round(hbsArmor / 5.0);
    }

    /**
     * Maps an HBS BattleMek location name to MegaMek's {@link Mek} location constant.
     *
     * @param hbsLocation HBS location name (e.g. {@code "CenterTorso"}, {@code "RightArm"})
     *
     * @return MegaMek location index, or {@code -1} if unrecognized
     */
    public static int mapHbsLocation(@Nullable String hbsLocation) {
        if (hbsLocation == null) {
            return -1;
        }
        return switch (hbsLocation.trim().toLowerCase(Locale.ROOT)) {
            case "head", "hd" -> Mek.LOC_HEAD;
            case "centertorso", "ct" -> Mek.LOC_CENTER_TORSO;
            case "lefttorso", "lt" -> Mek.LOC_LEFT_TORSO;
            case "righttorso", "rt" -> Mek.LOC_RIGHT_TORSO;
            case "leftarm", "la" -> Mek.LOC_LEFT_ARM;
            case "rightarm", "ra" -> Mek.LOC_RIGHT_ARM;
            case "leftleg", "ll" -> Mek.LOC_LEFT_LEG;
            case "rightleg", "rl" -> Mek.LOC_RIGHT_LEG;
            default -> -1;
        };
    }

    private boolean isIgnoredUpgrade(@Nullable String defId) {
        if (defId == null) {
            return false;
        }
        for (String prefix : equipmentTable.ignoreUpgradePrefixes()) {
            if (defId.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasDoubleHeatSinks(List<UnitInfo.InventoryItem> inventory) {
        for (UnitInfo.InventoryItem item : inventory) {
            String id = (item.componentDefId() == null) ? "" : item.componentDefId().toLowerCase(Locale.ROOT);
            if ((id.contains("heatsink") && id.contains("double"))
                  || id.contains("emod_kit_dhs")
                  || id.contains("emod_kit_cdhs")) {
                return true;
            }
        }
        return false;
    }

    static String detectDominantMissileAmmo(List<UnitInfo.InventoryItem> inventory, boolean isLrm) {
        int largestSize = 0;
        for (UnitInfo.InventoryItem item : inventory) {
            String sub = (item.weaponSubType() == null) ? "" : item.weaponSubType().toUpperCase(Locale.ROOT);
            String id = (item.componentDefId() == null) ? "" : item.componentDefId().toUpperCase(Locale.ROOT);
            if (isLrm) {
                if (sub.contains("LRM20") || id.contains("LRM20")) {
                    largestSize = Math.max(largestSize, 20);
                } else if (sub.contains("LRM15") || id.contains("LRM15")) {
                    largestSize = Math.max(largestSize, 15);
                } else if (sub.contains("LRM10") || id.contains("LRM10")) {
                    largestSize = Math.max(largestSize, 10);
                } else if (sub.contains("LRM5") || id.contains("LRM5")) {
                    largestSize = Math.max(largestSize, 5);
                }
            } else {
                if (sub.contains("SRM6") || id.contains("SRM6")) {
                    largestSize = Math.max(largestSize, 6);
                } else if (sub.contains("SRM4") || id.contains("SRM4")) {
                    largestSize = Math.max(largestSize, 4);
                } else if (sub.contains("SRM2") || id.contains("SRM2")) {
                    largestSize = Math.max(largestSize, 2);
                }
            }
        }
        if (isLrm) {
            return switch (largestSize) {
                case 5 -> "IS Ammo LRM-5";
                case 15 -> "IS Ammo LRM-15";
                case 20 -> "IS Ammo LRM-20";
                default -> "IS Ammo LRM-10";
            };
        }
        return switch (largestSize) {
            case 2 -> "IS Ammo SRM-2";
            case 4 -> "IS Ammo SRM-4";
            default -> "IS Ammo SRM-6";
        };
    }

    /**
     * Lists the engine, gyro, cockpit and actuator slots of each location, which items are then added after.
     */
    private static Map<Integer, List<String>> systemSlots(Mek mek) {
        return slotNames(mek, critical -> critical.getType() == CriticalSlot.TYPE_SYSTEM);
    }

    /**
     * Lists the slots that pass {@code filter} in each location, named as MegaMek itself writes them to an MTF file.
     */
    private static Map<Integer, List<String>> slotNames(Mek mek, Predicate<CriticalSlot> filter) {
        List<String> mtf = mek.getMtf().lines().toList();
        Map<Integer, List<String>> slots = new LinkedHashMap<>();
        for (int location : MtfFile.locationOrder) {
            if (location >= mek.locations()) {
                continue;
            }
            int firstRow = mtf.indexOf(mek.getLocationName(location) + ":") + 1;
            List<String> names = new ArrayList<>();
            for (int slot = 0; slot < mek.getNumberOfCriticalSlots(location); slot++) {
                CriticalSlot critical = mek.getCritical(location, slot);
                if ((critical != null) && filter.test(critical)) {
                    names.add(mtf.get(firstRow + slot));
                }
            }
            slots.put(location, names);
        }
        return slots;
    }

    /**
     * Places the slots that the stock structure and armor types take up (Endo Steel, Ferro-Fibrous and similar).
     *
     * @return {@code false}, leaving {@code slotsByLoc} unchanged, if the refit has no room for them
     */
    private static boolean placeStructureAndArmorSlots(Mek mek, Map<Integer, List<String>> slotsByLoc) {
        Map<Integer, List<String>> trial = new LinkedHashMap<>();
        slotsByLoc.forEach((location, slots) -> trial.put(location, new ArrayList<>(slots)));
        Map<Integer, List<String>> materials = slotNames(mek, critical -> (critical.getMount() != null)
              && (EquipmentType.isStructureType(critical.getMount().getType())
                    || EquipmentType.isArmorType(critical.getMount().getType())));
        for (Map.Entry<Integer, List<String>> entry : materials.entrySet()) {
            for (String material : entry.getValue()) {
                if (!placeInLocation(mek, trial, entry.getKey(), material, 1)
                      && !placeAnywhere(mek, trial, material, 1)) {
                    return false;
                }
            }
        }
        slotsByLoc.putAll(trial);
        return true;
    }

    private static boolean placeInLocation(
          Mek mek, Map<Integer, List<String>> slotsByLoc, int location, String name, int slotsNeeded) {
        List<String> slots = slotsByLoc.get(location);
        int capacity = mek.getNumberOfCriticalSlots(location);

        // An arm weapon that needs the room replaces the hand and then the lower arm actuator, as the rules allow
        if (((slots.size() + slotsNeeded) > capacity) && (slotsNeeded > 1)
              && slots.remove("Hand Actuator") && ((slots.size() + slotsNeeded) > capacity)) {
            slots.remove("Lower Arm Actuator");
        }
        if ((slots.size() + slotsNeeded) > capacity) {
            return false;
        }
        slots.addAll(Collections.nCopies(slotsNeeded, name));
        return true;
    }

    private static boolean placeAnywhere(
          Mek mek, Map<Integer, List<String>> slotsByLoc, String name, int slotsNeeded) {
        for (int location : SPILL_ORDER) {
            List<String> slots = slotsByLoc.get(location);
            if ((slots.size() + slotsNeeded) <= mek.getNumberOfCriticalSlots(location)) {
                slots.addAll(Collections.nCopies(slotsNeeded, name));
                return true;
            }
        }
        return false;
    }

    /**
     * Converts the exported armor to tabletop points, capped at each location's maximum, keyed by MTF line label.
     */
    private static Map<String, String> armorLines(UnitInfo unit, Mek mek) {
        Map<String, String> lines = new HashMap<>();
        for (UnitInfo.LocationDamage exported : unit.locations()) {
            int location = mapHbsLocation(exported.location());
            if (location < 0) {
                continue;
            }
            int maximum = (location == Mek.LOC_HEAD) ? MAX_HEAD_ARMOR : (2 * mek.getOInternal(location));
            int rear = 0;
            if (mek.hasRearArmor(location)) {
                double hbsRear = (exported.assignedRearArmor() == null) ? 0.0 : exported.assignedRearArmor();
                rear = Math.min(convertHbsArmorToTabletop(hbsRear), maximum);
                lines.put(armorLabel("RT" + mek.getLocationAbbr(location).charAt(0)), String.valueOf(rear));
            }
            int front = Math.min(convertHbsArmorToTabletop(exported.assignedArmor()), maximum - rear);
            lines.put(armorLabel(mek.getLocationAbbr(location)), String.valueOf(front));
        }
        return lines;
    }

    private static String armorLabel(String locationAbbreviation) {
        return locationAbbreviation.toLowerCase(Locale.ROOT) + " " + MtfFile.ARMOR;
    }

    private static String heatSinkTypeName(String heatSinkName) {
        return switch (heatSinkName) {
            case IS_DOUBLE_HEAT_SINK -> MtfFile.TECH_BASE_IS + " " + MtfFile.HS_DOUBLE;
            case CLAN_DOUBLE_HEAT_SINK -> MtfFile.TECH_BASE_CLAN + " " + MtfFile.HS_DOUBLE;
            default -> MtfFile.HS_SINGLE;
        };
    }

    /**
     * Writes the base Mek's MTF header with {@code changedLines} put in, followed by the refit's weapons and slots.
     *
     * @param changedLines new values keyed by lower-case MTF line label, colon included
     */
    private static String renderMtf(
          Mek base,
          Map<String, String> changedLines,
          int rulesLevel,
          List<String> weaponLines,
          Map<Integer, List<String>> slotsByLoc) {
        StringBuilder mtf = new StringBuilder();
        for (String line : base.getMtf().lines().toList()) {
            String label = line.substring(0, line.indexOf(':') + 1).toLowerCase(Locale.ROOT);
            if (MtfFile.WEAPONS.equals(label)) {
                break;
            }
            if (STOCK_ONLY_LINES.contains(label)) {
                continue;
            }
            String value = changedLines.get(label);
            if (MtfFile.RULES_LEVEL.equals(label)) {
                int stockLevel = Integer.parseInt(line.substring(label.length()).trim());
                mtf.append(label).append(Math.max(stockLevel, rulesLevel));
            } else if (value == null) {
                mtf.append(line);
            } else if (label.endsWith(" " + MtfFile.ARMOR) && !changedLines.containsKey(MtfFile.ARMOR)) {
                // Patchwork armor names the type between the label and the points
                mtf.append(line, 0, line.lastIndexOf(':') + 1).append(value);
            } else {
                mtf.append(label).append(value);
            }
            mtf.append('\n');
        }

        mtf.append("Weapons:").append(weaponLines.size()).append('\n');
        weaponLines.forEach(weapon -> mtf.append(weapon).append('\n'));
        slotsByLoc.forEach((location, slots) -> {
            mtf.append('\n').append(base.getLocationName(location)).append(":\n");
            for (int row = 0; row < MTF_ROWS_PER_LOCATION; row++) {
                mtf.append((row < slots.size()) ? slots.get(row) : MtfFile.EMPTY).append('\n');
            }
        });
        return mtf.toString();
    }

    /**
     * Builds an empty standard-tech biped for a chassis that MegaMek has no unit for.
     */
    private static Mek createBlankMek(UnitInfo unit, int campaignYear) {
        int tonnage = resolveTonnage(unit);
        int walkMp = resolveWalkMp(unit);
        BipedMek mek = new BipedMek();
        mek.setChassis(((unit.name() == null) || unit.name().isBlank()) ? "Custom Mek" : unit.name().trim());
        mek.setModel("Custom");
        mek.setYear(Math.max(campaignYear, 3025));
        mek.setWeight(tonnage);
        mek.setTechLevel(TechConstants.T_INTRO_BOX_SET);
        mek.setEngine(new Engine(resolveEngineRating(unit, tonnage, walkMp), Engine.NORMAL_ENGINE, 0));
        mek.setOriginalWalkMP(walkMp);
        mek.setStructureType(EquipmentType.T_STRUCTURE_STANDARD);
        mek.setStructureTechLevel(TechConstants.T_INTRO_BOX_SET);
        mek.setArmorType(EquipmentType.T_ARMOR_STANDARD);
        mek.setArmorTechLevel(TechConstants.T_INTRO_BOX_SET);
        mek.autoSetInternal();
        mek.addEngineCrits();
        mek.addGyro();
        mek.addCockpit();
        for (int location = 0; location < mek.locations(); location++) {
            mek.initializeArmor(0, location);
            if (mek.hasRearArmor(location)) {
                mek.initializeRearArmor(0, location);
            }
        }
        return mek;
    }

    private static int resolveTonnage(UnitInfo unit) {
        return Math.clamp(Math.round(unit.tonnage() / 5.0) * 5, 20, 100);
    }

    private static int resolveWalkMp(UnitInfo unit) {
        if (unit.walkVelocity() > 0.0) {
            for (int i = 0; i < HBS_WALK_THRESHOLDS.length; i++) {
                if (unit.walkVelocity() <= (HBS_WALK_THRESHOLDS[i] + 5)) {
                    return HBS_WALK_MPS[i];
                }
            }
            return 9;
        }
        if (unit.topSpeed() > 0.0) {
            return Math.clamp(Math.round(unit.topSpeed() / 20.0), 2, 9);
        }
        return 4;
    }

    private static int resolveEngineRating(UnitInfo unit, int tonnage, int walkMp) {
        for (UnitInfo.InventoryItem item : unit.inventory()) {
            Matcher engine = MECH_ENGINEER_ENGINE.matcher(Objects.requireNonNullElse(item.componentDefId(), ""));
            if (engine.find()) {
                return Math.clamp(Integer.parseInt(engine.group(1)), 60, 400);
            }
        }
        return Math.clamp(tonnage * walkMp, 60, 400);
    }

    private static String shortUnitTag(String guid, int baySlot) {
        String cleaned = (guid == null) ? "" : guid.replaceAll("[^A-Za-z0-9]", "");
        if (cleaned.length() >= 4) {
            return cleaned.substring(cleaned.length() - 4).toUpperCase(Locale.ROOT);
        }
        return "B" + Math.max(0, baySlot);
    }

    private static String sanitizeMtfFilename(String raw) {
        return raw.replaceAll("[^A-Za-z0-9._\\- ()]", "_").replaceAll("\\s+", " ").trim();
    }

    private static @Nullable String lookupIgnoreCase(Map<String, String> map, String key) {
        String exact = map.get(key);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, String> entry : map.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static @Nullable String matchByPrefix(Map<String, String> prefixes, String defId) {
        String bestKey = null;
        String bestVal = null;
        String lower = defId.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> entry : prefixes.entrySet()) {
            String keyLower = entry.getKey().toLowerCase(Locale.ROOT);
            if (lower.startsWith(keyLower) && ((bestKey == null) || (entry.getKey().length() > bestKey.length()))) {
                bestKey = entry.getKey();
                bestVal = entry.getValue();
            }
        }
        return bestVal;
    }

    /**
     * Outcome of attempting to generate and validate a custom MTF unit.
     *
     * @param success      {@code true} when generation and parser validation succeeded
     * @param mek          validated custom {@link Mek} entity, or {@code null} on failure
     * @param mtfFile      path to written {@code .mtf} file, or {@code null} on failure
     * @param fileName     basename of the {@code .mtf} file, or {@code null} on failure
     * @param errorMessage failure diagnostic, or {@code null} on success
     * @param notes        non-fatal translation notes (e.g., skipped HBS upgrades)
     * @param warnings     differences from the HBS unit that the player should check
     */
    public record BuildResult(
          boolean success,
          @Nullable Mek mek,
          @Nullable Path mtfFile,
          @Nullable String fileName,
          @Nullable String errorMessage,
          List<String> notes,
          List<String> warnings) {

        static BuildResult success(
              Mek mek, Path mtfFile, String fileName, List<String> notes, List<String> warnings) {
            return new BuildResult(
                  true, mek, mtfFile, fileName, null, List.copyOf(notes), List.copyOf(warnings));
        }

        static BuildResult failure(String errorMessage, List<String> notes) {
            return new BuildResult(false, null, null, null, errorMessage, List.copyOf(notes), List.of());
        }
    }
}
