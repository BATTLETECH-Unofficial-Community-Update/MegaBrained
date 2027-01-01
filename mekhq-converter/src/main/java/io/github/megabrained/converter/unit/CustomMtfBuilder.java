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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import io.github.megabrained.converter.mapping.MappingTables;
import io.github.megabrained.converter.model.UnitInfo;
import jakarta.annotation.Nullable;
import megamek.common.CriticalSlot;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.WeaponType;
import megamek.common.loaders.MekFileParser;
import megamek.common.loaders.MtfFile;
import megamek.common.units.BipedMek;
import megamek.common.units.Entity;
import megamek.common.units.Mek;
import megamek.logging.MMLogger;

/**
 * Generates and parser-validates MegaMek {@code .mtf} files for refitted or custom HBS BattleMeks, converting HBS 5x
 * armor values to tabletop scale and packing mapped weapons, ammunition, heat sinks, and jump jets into critical slots.
 */
public final class CustomMtfBuilder {
    private static final MMLogger LOGGER = MMLogger.create(CustomMtfBuilder.class);

    private static final int MAX_HEAD_ARMOR = 9;
    private static final int STANDARD_SLOTS = 12;
    private static final int COMPACT_SLOTS = 6;
    private static final int ENGINE_BASE_HEATSINKS = 10;

    private static final int[] HBS_WALK_THRESHOLDS = { 95, 120, 145, 170, 195, 220 };
    private static final int[] HBS_WALK_MPS = { 3, 4, 5, 6, 7, 8 };

    private static final int[] LOCATION_ORDER = {
        Mek.LOC_LEFT_ARM,
        Mek.LOC_RIGHT_ARM,
        Mek.LOC_LEFT_TORSO,
        Mek.LOC_RIGHT_TORSO,
        Mek.LOC_CENTER_TORSO,
        Mek.LOC_HEAD,
        Mek.LOC_LEFT_LEG,
        Mek.LOC_RIGHT_LEG
    };

    private static final int[] HEATSINK_SPILL_ORDER = {
        Mek.LOC_LEFT_TORSO,
        Mek.LOC_RIGHT_TORSO,
        Mek.LOC_LEFT_LEG,
        Mek.LOC_RIGHT_LEG,
        Mek.LOC_LEFT_ARM,
        Mek.LOC_RIGHT_ARM,
        Mek.LOC_CENTER_TORSO,
        Mek.LOC_HEAD
    };

    private static final Map<Integer, int[]> TABLETOP_IS_BY_TONNAGE = Map.ofEntries(
          // { HD, CT, LT/RT, LA/RA, LL/RL }
          Map.entry(20, new int[] { 3, 6, 5, 3, 4 }),
          Map.entry(25, new int[] { 3, 8, 6, 4, 6 }),
          Map.entry(30, new int[] { 3, 10, 7, 5, 7 }),
          Map.entry(35, new int[] { 3, 11, 8, 6, 8 }),
          Map.entry(40, new int[] { 3, 12, 10, 6, 10 }),
          Map.entry(45, new int[] { 3, 14, 11, 7, 11 }),
          Map.entry(50, new int[] { 3, 16, 12, 8, 12 }),
          Map.entry(55, new int[] { 3, 18, 13, 9, 13 }),
          Map.entry(60, new int[] { 3, 20, 14, 10, 14 }),
          Map.entry(65, new int[] { 3, 21, 15, 10, 15 }),
          Map.entry(70, new int[] { 3, 22, 15, 11, 15 }),
          Map.entry(75, new int[] { 3, 23, 16, 12, 16 }),
          Map.entry(80, new int[] { 3, 25, 17, 13, 17 }),
          Map.entry(85, new int[] { 3, 27, 18, 14, 18 }),
          Map.entry(90, new int[] { 3, 29, 19, 15, 19 }),
          Map.entry(95, new int[] { 3, 30, 20, 16, 20 }),
          Map.entry(100, new int[] { 3, 31, 21, 17, 21 })
    );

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
        try {
            int tonnage = resolveTonnage(unit, stockMek);
            int walkMp = resolveWalkMp(unit, stockMek);
            int engineRating = resolveEngineRating(unit, stockMek, tonnage, walkMp);
            String engineName = resolveEngineName(stockMek, engineRating);
            String chassis = resolveChassisName(unit, stockMek);
            String model = resolveCustomModelName(unit, stockMek);
            String techBase = ((stockMek != null) && stockMek.isClan()) ? "Clan" : "Inner Sphere";
            int era = (stockMek != null) ? Math.max(stockMek.getYear(), 2400) : Math.max(campaignYear, 3025);

            // Detect double heat sinks and dominant missile launcher sizes for generic HBS ammo mapping
            boolean useDoubleHeatSinks = hasDoubleHeatSinks(unit.inventory());
            String dominantLrmAmmo = detectDominantMissileAmmo(unit.inventory(), true);
            String dominantSrmAmmo = detectDominantMissileAmmo(unit.inventory(), false);

            // Build per-location fixed system slots
            Map<Integer, List<String>> slotsByLoc = initializeFixedSlots(stockMek);

            // Track weapons summary, jump jets, and external heat sinks
            List<WeaponSummaryEntry> weaponSummary = new ArrayList<>();
            int jumpJetCount = 0;
            int mountedHeatSinkCount = 0;

            Entity critProbeEntity = (stockMek != null) ? stockMek : new BipedMek();
            int rulesLevel = useDoubleHeatSinks ? 2 : 1;

            for (UnitInfo.InventoryItem item : unit.inventory()) {
                if (isIgnoredUpgrade(item.componentDefId())) {
                    notes.add("Skipped HBS upgrade '" + item.componentDefId() + "' (no direct tabletop slot)");
                    continue;
                }

                String mmEquipName = resolveEquipmentName(item, dominantLrmAmmo, dominantSrmAmmo);
                if (mmEquipName == null) {
                    return BuildResult.failure(
                          "Unmapped equipment '" + item.componentDefId()
                                + "' (" + item.componentDefType() + ") in " + item.mountedLocation(),
                          notes);
                }

                EquipmentType eqType = EquipmentType.get(mmEquipName);
                if (eqType == null) {
                    return BuildResult.failure(
                          "MegaMek EquipmentType not found for mapped name '" + mmEquipName
                                + "' (from '" + item.componentDefId() + "')",
                          notes);
                }

                int loc = mapHbsLocation(item.mountedLocation());
                if (loc < 0) {
                    return BuildResult.failure(
                          "Unknown HBS mounted location '" + item.mountedLocation() + "'", notes);
                }

                if ("JumpJet".equalsIgnoreCase(item.componentDefType())
                      || "Jump Jet".equalsIgnoreCase(mmEquipName)) {
                    jumpJetCount++;
                } else if ("HeatSink".equalsIgnoreCase(item.componentDefType())
                      || "Heat Sink".equalsIgnoreCase(mmEquipName)
                      || "ISDoubleHeatSink".equalsIgnoreCase(mmEquipName)) {
                    mountedHeatSinkCount++;
                    // Normalize all heat sinks to the chassis heat sink type
                    mmEquipName = useDoubleHeatSinks ? "ISDoubleHeatSink" : "Heat Sink";
                    eqType = EquipmentType.get(mmEquipName);
                }

                int critsNeeded = Math.max(1, eqType.getNumCriticalSlots(critProbeEntity));
                if (!placeItemInLocation(slotsByLoc, loc, mmEquipName, critsNeeded,
                      "Heat Sink".equals(mmEquipName) || "ISDoubleHeatSink".equals(mmEquipName))) {
                    return BuildResult.failure(
                          "Critical slot overflow placing '" + mmEquipName + "' (" + critsNeeded
                                + " slots) in " + locationHeader(loc),
                          notes);
                }

                if (eqType instanceof WeaponType) {
                    weaponSummary.add(new WeaponSummaryEntry(eqType.getName(), locationHeader(loc)));
                    if (eqType.getTechLevel(era) > 1) {
                        rulesLevel = Math.max(rulesLevel, 2);
                    }
                }
            }

            // Fusion engines integrate engineRating / 25 heat sinks (capped at 10); any remaining base heat sinks
            // must be placed into critical slots so MtfFile matches total heat sink count.
            int totalHeatSinks = ENGINE_BASE_HEATSINKS + mountedHeatSinkCount;
            int engineIntegrated = Math.min(ENGINE_BASE_HEATSINKS, engineRating / 25);
            int requiredCritHeatSinks = Math.max(0, totalHeatSinks - engineIntegrated);
            int extraBaseHeatSinksToPlace = Math.max(0, requiredCritHeatSinks - mountedHeatSinkCount);
            String hsCritName = useDoubleHeatSinks ? "ISDoubleHeatSink" : "Heat Sink";
            int hsCrits = useDoubleHeatSinks ? 3 : 1;

            for (int i = 0; i < extraBaseHeatSinksToPlace; i++) {
                if (!placeSpillItem(slotsByLoc, hsCritName, hsCrits)) {
                    return BuildResult.failure(
                          "Critical slot overflow placing engine-overflow heat sink (" + hsCritName + ")",
                          notes);
                }
            }

            // Convert HBS 5x armor to tabletop values clamped to tabletop location maximums
            ArmorPlan armorPlan = convertArmor(unit, stockMek, tonnage);

            String mtfText = renderMtf(
                  chassis,
                  model,
                  techBase,
                  era,
                  rulesLevel,
                  tonnage,
                  engineName,
                  totalHeatSinks,
                  useDoubleHeatSinks,
                  walkMp,
                  jumpJetCount,
                  armorPlan,
                  weaponSummary,
                  slotsByLoc);

            String safeFileName = sanitizeMtfFilename(chassis + " " + model) + ".mtf";
            Path mekfilesDir = outputUserDataDir.resolve("data").resolve("mekfiles");
            Files.createDirectories(mekfilesDir);
            Path mtfPath = mekfilesDir.resolve(safeFileName);
            Files.writeString(mtfPath, mtfText, StandardCharsets.UTF_8);

            // Validate by parsing back through MegaMek's MekFileParser
            Entity parsed;
            try {
                parsed = new MekFileParser(mtfPath.toFile()).getEntity();
            } catch (Exception ex) {
                Files.deleteIfExists(mtfPath);
                return BuildResult.failure(
                      "MekFileParser rejected generated MTF '" + safeFileName + "': " + ex.getMessage(),
                      notes);
            }

            if (!(parsed instanceof Mek parsedMek)) {
                Files.deleteIfExists(mtfPath);
                return BuildResult.failure(
                      "MekFileParser returned non-Mek or null entity for '" + safeFileName + "'",
                      notes);
            }

            if (externalUserDir != null) {
                Path extMekfiles = externalUserDir.resolve("data").resolve("mekfiles");
                Files.createDirectories(extMekfiles);
                Files.writeString(extMekfiles.resolve(safeFileName), mtfText, StandardCharsets.UTF_8);
            }

            LOGGER.info("Generated and validated custom MTF '{}' ({}t, {} weapons)",
                  safeFileName, tonnage, weaponSummary.size());
            return BuildResult.success(parsedMek, mtfPath, safeFileName, notes);
        } catch (IOException ex) {
            return BuildResult.failure("I/O error writing custom MTF: " + ex.getMessage(), notes);
        }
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

    private static Map<Integer, List<String>> initializeFixedSlots(@Nullable Mek stockMek) {
        Map<Integer, List<String>> slots = new LinkedHashMap<>();
        for (int loc : LOCATION_ORDER) {
            slots.put(loc, new ArrayList<>());
        }

        if (stockMek != null) {
            for (int loc : LOCATION_ORDER) {
                List<String> locSlots = slots.get(loc);
                int maxSlots = stockMek.getNumberOfCriticalSlots(loc);
                for (int s = 0; s < maxSlots; s++) {
                    CriticalSlot cs = stockMek.getCritical(loc, s);
                    if ((cs != null) && (cs.getType() == CriticalSlot.TYPE_SYSTEM)) {
                        String sysName = stockMek.getSystemName(cs.getIndex());
                        locSlots.add(sysName);
                    }
                }
            }
        } else {
            // Standard BipedMek fixed system slots
            slots.get(Mek.LOC_LEFT_ARM).addAll(
                  List.of("Shoulder", "Upper Arm Actuator", "Lower Arm Actuator", "Hand Actuator"));
            slots.get(Mek.LOC_RIGHT_ARM).addAll(
                  List.of("Shoulder", "Upper Arm Actuator", "Lower Arm Actuator", "Hand Actuator"));
            slots.get(Mek.LOC_CENTER_TORSO).addAll(List.of(
                  "Fusion Engine", "Fusion Engine", "Fusion Engine",
                  "Gyro", "Gyro", "Gyro", "Gyro",
                  "Fusion Engine", "Fusion Engine", "Fusion Engine"));
            slots.get(Mek.LOC_HEAD).addAll(List.of(
                  "Life Support", "Sensors", "Cockpit", "Sensors", "Life Support"));
            slots.get(Mek.LOC_LEFT_LEG).addAll(
                  List.of("Hip", "Upper Leg Actuator", "Lower Leg Actuator", "Foot Actuator"));
            slots.get(Mek.LOC_RIGHT_LEG).addAll(
                  List.of("Hip", "Upper Leg Actuator", "Lower Leg Actuator", "Foot Actuator"));
        }
        return slots;
    }

    private static boolean placeItemInLocation(
          Map<Integer, List<String>> slotsByLoc,
          int loc,
          String critName,
          int critsNeeded,
          boolean allowSpill) {
        List<String> target = slotsByLoc.get(loc);
        int cap = maxSlotsForLocation(loc);

        // If an arm weapon needs 1-2 extra slots, drop Hand Actuator / Lower Arm Actuator per BattleTech rules
        if (((loc == Mek.LOC_LEFT_ARM) || (loc == Mek.LOC_RIGHT_ARM))
              && (target.size() + critsNeeded > cap)) {
            if (target.remove("Hand Actuator") && (target.size() + critsNeeded > cap)) {
                target.remove("Lower Arm Actuator");
            }
        }

        if (target.size() + critsNeeded <= cap) {
            for (int i = 0; i < critsNeeded; i++) {
                target.add(critName);
            }
            return true;
        }
        return allowSpill && placeSpillItem(slotsByLoc, critName, critsNeeded);
    }

    private static boolean placeSpillItem(Map<Integer, List<String>> slotsByLoc, String critName, int critsNeeded) {
        for (int loc : HEATSINK_SPILL_ORDER) {
            List<String> target = slotsByLoc.get(loc);
            if (target.size() + critsNeeded <= maxSlotsForLocation(loc)) {
                for (int i = 0; i < critsNeeded; i++) {
                    target.add(critName);
                }
                return true;
            }
        }
        return false;
    }

    private static ArmorPlan convertArmor(UnitInfo unit, @Nullable Mek stockMek, int tonnage) {
        Map<Integer, Integer> front = new LinkedHashMap<>();
        Map<Integer, Integer> rear = new LinkedHashMap<>();
        for (int loc : LOCATION_ORDER) {
            front.put(loc, 0);
        }
        rear.put(Mek.LOC_LEFT_TORSO, 0);
        rear.put(Mek.LOC_RIGHT_TORSO, 0);
        rear.put(Mek.LOC_CENTER_TORSO, 0);

        for (UnitInfo.LocationDamage locDmg : unit.locations()) {
            int loc = mapHbsLocation(locDmg.location());
            if (loc < 0) {
                continue;
            }
            int isMax = internalStructureFor(stockMek, tonnage, loc);
            int maxAllowed = (loc == Mek.LOC_HEAD) ? MAX_HEAD_ARMOR : (2 * isMax);
            int ttFront = convertHbsArmorToTabletop(locDmg.assignedArmor());

            if (rear.containsKey(loc)) {
                double rawRear = (locDmg.assignedRearArmor() != null && locDmg.assignedRearArmor() >= 0.0)
                      ? locDmg.assignedRearArmor() : 0.0;
                int ttRear = convertHbsArmorToTabletop(rawRear);
                if (ttFront + ttRear > maxAllowed) {
                    ttRear = Math.min(ttRear, maxAllowed);
                    ttFront = Math.max(0, maxAllowed - ttRear);
                }
                front.put(loc, ttFront);
                rear.put(loc, ttRear);
            } else {
                front.put(loc, Math.clamp(ttFront, 0, maxAllowed));
            }
        }
        return new ArmorPlan(front, rear);
    }

    private static int internalStructureFor(@Nullable Mek stockMek, int tonnage, int loc) {
        if (stockMek != null) {
            return stockMek.getOInternal(loc);
        }
        int rounded = Math.clamp((int) (Math.round(tonnage / 5.0) * 5), 20, 100);
        int[] row = TABLETOP_IS_BY_TONNAGE.getOrDefault(rounded, new int[] { 3, 16, 12, 8, 12 });
        return switch (loc) {
            case Mek.LOC_HEAD -> row[0];
            case Mek.LOC_CENTER_TORSO -> row[1];
            case Mek.LOC_LEFT_TORSO, Mek.LOC_RIGHT_TORSO -> row[2];
            case Mek.LOC_LEFT_ARM, Mek.LOC_RIGHT_ARM -> row[3];
            case Mek.LOC_LEFT_LEG, Mek.LOC_RIGHT_LEG -> row[4];
            default -> 10;
        };
    }

    private static String renderMtf(
          String chassis,
          String model,
          String techBase,
          int era,
          int rulesLevel,
          int tonnage,
          String engineName,
          int totalHeatSinks,
          boolean doubleHeatSinks,
          int walkMp,
          int jumpMp,
          ArmorPlan armor,
          List<WeaponSummaryEntry> weapons,
          Map<Integer, List<String>> slotsByLoc) {
        StringBuilder sb = new StringBuilder();
        sb.append(MtfFile.UUID).append(UUID.randomUUID()).append('\n');
        sb.append(MtfFile.GENERATOR).append("MegaBrained hbs2mekhq 0.1.0\n");
        sb.append(MtfFile.CHASSIS).append(chassis).append('\n');
        sb.append(MtfFile.MODEL).append(model).append('\n');
        sb.append('\n');
        sb.append("Config:Biped\n");
        sb.append(MtfFile.TECH_BASE).append(techBase).append('\n');
        sb.append(MtfFile.ERA).append(era).append('\n');
        sb.append(MtfFile.SOURCE).append("MegaBrained HBS BattleTech Export\n");
        sb.append(MtfFile.RULES_LEVEL).append(rulesLevel).append('\n');
        sb.append('\n');
        sb.append(MtfFile.MASS).append(tonnage).append('\n');
        sb.append(MtfFile.ENGINE).append(engineName).append('\n');
        sb.append(MtfFile.STRUCTURE).append("IS Standard\n");
        sb.append(MtfFile.MYOMER).append("Standard\n");
        sb.append('\n');
        sb.append(MtfFile.HEAT_SINKS).append(totalHeatSinks).append(' ')
              .append(doubleHeatSinks ? "IS Double" : "Single").append('\n');
        sb.append(MtfFile.WALK_MP).append(walkMp).append('\n');
        sb.append(MtfFile.JUMP_MP).append(jumpMp).append('\n');
        sb.append('\n');
        sb.append(MtfFile.ARMOR).append("Standard(Inner Sphere)\n");
        sb.append("LA armor:").append(armor.front().get(Mek.LOC_LEFT_ARM)).append('\n');
        sb.append("RA armor:").append(armor.front().get(Mek.LOC_RIGHT_ARM)).append('\n');
        sb.append("LT armor:").append(armor.front().get(Mek.LOC_LEFT_TORSO)).append('\n');
        sb.append("RT armor:").append(armor.front().get(Mek.LOC_RIGHT_TORSO)).append('\n');
        sb.append("CT armor:").append(armor.front().get(Mek.LOC_CENTER_TORSO)).append('\n');
        sb.append("HD armor:").append(armor.front().get(Mek.LOC_HEAD)).append('\n');
        sb.append("LL armor:").append(armor.front().get(Mek.LOC_LEFT_LEG)).append('\n');
        sb.append("RL armor:").append(armor.front().get(Mek.LOC_RIGHT_LEG)).append('\n');
        sb.append("RTL armor:").append(armor.rear().get(Mek.LOC_LEFT_TORSO)).append('\n');
        sb.append("RTR armor:").append(armor.rear().get(Mek.LOC_RIGHT_TORSO)).append('\n');
        sb.append("RTC armor:").append(armor.rear().get(Mek.LOC_CENTER_TORSO)).append('\n');
        sb.append('\n');
        sb.append("Weapons:").append(weapons.size()).append('\n');
        for (WeaponSummaryEntry w : weapons) {
            sb.append(w.weaponName()).append(", ").append(w.locationName()).append('\n');
        }
        sb.append('\n');

        for (int loc : LOCATION_ORDER) {
            sb.append(locationHeader(loc)).append(":\n");
            List<String> locSlots = slotsByLoc.get(loc);
            // Head has 6 slots with Sensors/Life Support at indices 4-5; place any extra head item at index 3
            if (loc == Mek.LOC_HEAD) {
                List<String> headSlots = formatHeadSlots(locSlots);
                for (int i = 0; i < STANDARD_SLOTS; i++) {
                    sb.append(i < headSlots.size() ? headSlots.get(i) : MtfFile.EMPTY).append('\n');
                }
            } else {
                for (int i = 0; i < STANDARD_SLOTS; i++) {
                    sb.append(i < locSlots.size() ? locSlots.get(i) : MtfFile.EMPTY).append('\n');
                }
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static List<String> formatHeadSlots(List<String> rawHeadSlots) {
        List<String> extras = new ArrayList<>();
        for (String slot : rawHeadSlots) {
            String lower = slot.toLowerCase(Locale.ROOT);
            if (!"life support".equals(lower) && !"sensors".equals(lower) && !lower.contains("cockpit")) {
                extras.add(slot);
            }
        }
        List<String> ordered = new ArrayList<>(COMPACT_SLOTS);
        ordered.add("Life Support");
        ordered.add("Sensors");
        ordered.add("Cockpit");
        ordered.add(extras.isEmpty() ? MtfFile.EMPTY : extras.getFirst());
        ordered.add("Sensors");
        ordered.add("Life Support");
        return ordered;
    }

    private static int maxSlotsForLocation(int loc) {
        return switch (loc) {
            case Mek.LOC_HEAD, Mek.LOC_LEFT_LEG, Mek.LOC_RIGHT_LEG -> COMPACT_SLOTS;
            default -> STANDARD_SLOTS;
        };
    }

    private static String locationHeader(int loc) {
        return switch (loc) {
            case Mek.LOC_LEFT_ARM -> "Left Arm";
            case Mek.LOC_RIGHT_ARM -> "Right Arm";
            case Mek.LOC_LEFT_TORSO -> "Left Torso";
            case Mek.LOC_RIGHT_TORSO -> "Right Torso";
            case Mek.LOC_CENTER_TORSO -> "Center Torso";
            case Mek.LOC_HEAD -> "Head";
            case Mek.LOC_LEFT_LEG -> "Left Leg";
            case Mek.LOC_RIGHT_LEG -> "Right Leg";
            default -> "Center Torso";
        };
    }

    private static int resolveTonnage(UnitInfo unit, @Nullable Mek stockMek) {
        if (stockMek != null) {
            return (int) Math.round(stockMek.getWeight());
        }
        int rounded = (int) (Math.round(unit.tonnage() / 5.0) * 5);
        return Math.clamp(rounded, 20, 100);
    }

    private static int resolveWalkMp(UnitInfo unit, @Nullable Mek stockMek) {
        if (stockMek != null) {
            return Math.max(1, stockMek.getOriginalWalkMP());
        }
        if (unit.walkVelocity() > 0.0) {
            for (int i = 0; i < HBS_WALK_THRESHOLDS.length; i++) {
                if (unit.walkVelocity() <= HBS_WALK_THRESHOLDS[i] + 5) {
                    return HBS_WALK_MPS[i];
                }
            }
            return 9;
        }
        if (unit.topSpeed() > 0.0) {
            return Math.clamp((int) Math.round(unit.topSpeed() / 20.0), 2, 9);
        }
        return 4;
    }

    private static int resolveEngineRating(UnitInfo unit, @Nullable Mek stockMek, int tonnage, int walkMp) {
        if ((stockMek != null) && stockMek.hasEngine()) {
            return stockMek.getEngine().getRating();
        }
        for (UnitInfo.InventoryItem item : unit.inventory()) {
            String id = item.componentDefId();
            if ((id != null) && id.toLowerCase(Locale.ROOT).startsWith("emod_engine_")) {
                String suffix = id.substring("emod_engine_".length()).replaceAll("[^0-9]", "");
                if (!suffix.isEmpty()) {
                    try {
                        int parsed = Integer.parseInt(suffix);
                        if ((parsed >= 60) && (parsed <= 400)) {
                            return parsed;
                        }
                    } catch (NumberFormatException ignored) {
                        // Fall through to tonnage * walkMp estimate.
                    }
                }
            }
        }
        int raw = tonnage * walkMp;
        return Math.clamp((int) (Math.round(raw / 5.0) * 5), 60, 400);
    }

    private static String resolveEngineName(@Nullable Mek stockMek, int engineRating) {
        if ((stockMek != null) && stockMek.hasEngine()) {
            return stockMek.getEngine().getEngineName() + " Engine";
        }
        return engineRating + " Fusion Engine";
    }

    private static String resolveChassisName(UnitInfo unit, @Nullable Mek stockMek) {
        if (stockMek != null) {
            return stockMek.getChassis();
        }
        if ((unit.name() != null) && !unit.name().isBlank()) {
            return unit.name().trim();
        }
        return "Custom Mek";
    }

    private static String resolveCustomModelName(UnitInfo unit, @Nullable Mek stockMek) {
        String base = (stockMek != null) ? stockMek.getModel() : "Custom";
        String suffix = shortUnitTag(unit.guid(), unit.baySlot());
        return base + " (HBS-" + suffix + ")";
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

    private record ArmorPlan(Map<Integer, Integer> front, Map<Integer, Integer> rear) {
    }

    private record WeaponSummaryEntry(String weaponName, String locationName) {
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
     */
    public record BuildResult(
          boolean success,
          @Nullable Mek mek,
          @Nullable Path mtfFile,
          @Nullable String fileName,
          @Nullable String errorMessage,
          List<String> notes) {

        static BuildResult success(Mek mek, Path mtfFile, String fileName, List<String> notes) {
            return new BuildResult(true, mek, mtfFile, fileName, null, List.copyOf(notes));
        }

        static BuildResult failure(String errorMessage, List<String> notes) {
            return new BuildResult(false, null, null, null, errorMessage, List.copyOf(notes));
        }
    }
}
