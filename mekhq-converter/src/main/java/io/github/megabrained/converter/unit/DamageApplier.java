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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.TextHelper;
import io.github.megabrained.converter.model.UnitInfo;
import jakarta.annotation.Nullable;
import megamek.common.CriticalSlot;
import megamek.common.equipment.AmmoType;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.IArmorState;
import megamek.common.equipment.Mounted;
import megamek.common.units.Entity;
import megamek.common.units.Mek;
import megamek.common.units.Tank;

/**
 * Transfers proportional HBS armor, rear armor, internal structure, and destroyed component damage onto MegaMek
 * {@link Entity} instances (both BattleMeks and ground vehicles).
 */
public final class DamageApplier {
    private final CustomMtfBuilder equipmentResolver;

    /**
     * Creates a damage applier using {@code equipmentResolver} to match destroyed HBS components to MegaMek mounts.
     *
     * @param equipmentResolver custom MTF builder providing equipment ID resolution
     */
    public DamageApplier(CustomMtfBuilder equipmentResolver) {
        this.equipmentResolver = Objects.requireNonNull(equipmentResolver, "equipmentResolver");
    }

    /**
     * Applies proportional battle damage from {@code unitInfo} onto {@code entity}.
     *
     * @param entity   target MegaMek entity
     * @param unitInfo source HBS unit snapshot
     *
     * @return concise summary of damage applied (empty string when undamaged)
     */
    public String applyDamage(Entity entity, UnitInfo unitInfo) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(unitInfo, "unitInfo");

        List<String> notes = new ArrayList<>();

        for (UnitInfo.LocationDamage locDmg : unitInfo.locations()) {
            int loc = resolveLocationIndex(entity, locDmg.location());
            if ((loc < 0) || (loc >= entity.locations())) {
                continue;
            }

            boolean destroyed = "Destroyed".equalsIgnoreCase(locDmg.damageLevel())
                  || (locDmg.currentInternalStructure() <= 0.0);

            if (destroyed) {
                entity.setArmor(IArmorState.ARMOR_DESTROYED, loc);
                if (entity.hasRearArmor(loc)) {
                    entity.setArmor(IArmorState.ARMOR_DESTROYED, loc, true);
                }
                entity.setInternal(IArmorState.ARMOR_DESTROYED, loc);
                destroyLocationCriticals(entity, loc);
                notes.add(Messages.getString("DamageApplier.locationDestroyed", entity.getLocationAbbr(loc)));
                continue;
            }

            // Front armor proportional transfer
            int origArmor = entity.getOArmor(loc);
            if ((origArmor > 0) && (locDmg.assignedArmor() > 0.0)) {
                int newArmor = scaleProportional(origArmor, locDmg.currentArmor(), locDmg.assignedArmor(), false);
                if (newArmor < origArmor) {
                    entity.setArmor(newArmor, loc);
                    notes.add(Messages.getString("DamageApplier.armor",
                          entity.getLocationAbbr(loc), newArmor, origArmor));
                }
            }

            // Rear armor proportional transfer
            if (entity.hasRearArmor(loc)
                  && (locDmg.assignedRearArmor() != null)
                  && (locDmg.assignedRearArmor() > 0.0)) {
                int origRear = entity.getOArmor(loc, true);
                double curRear = (locDmg.currentRearArmor() == null) ? 0.0 : locDmg.currentRearArmor();
                if (origRear > 0) {
                    int newRear = scaleProportional(origRear, curRear, locDmg.assignedRearArmor(), false);
                    if (newRear < origRear) {
                        entity.setArmor(newRear, loc, true);
                        notes.add(Messages.getString("DamageApplier.rearArmor",
                              entity.getLocationAbbr(loc), newRear, origRear));
                    }
                }
            }

            // Internal structure proportional transfer
            int origIs = entity.getOInternal(loc);
            if ((origIs > 0) && (locDmg.maxInternalStructure() != null) && (locDmg.maxInternalStructure() > 0.0)) {
                int newIs = scaleProportional(
                      origIs, locDmg.currentInternalStructure(), locDmg.maxInternalStructure(), true);
                if (newIs < origIs) {
                    entity.setInternal(newIs, loc);
                    notes.add(Messages.getString("DamageApplier.internalStructure",
                          entity.getLocationAbbr(loc), newIs, origIs));
                }
            }
        }

        // Mark destroyed mounted components
        String dominantLrmAmmo = CustomMtfBuilder.detectDominantMissileAmmo(unitInfo.inventory(), true);
        String dominantSrmAmmo = CustomMtfBuilder.detectDominantMissileAmmo(unitInfo.inventory(), false);
        for (UnitInfo.InventoryItem item : unitInfo.inventory()) {
            if (!"Destroyed".equalsIgnoreCase(item.damageLevel())) {
                continue;
            }
            int loc = resolveLocationIndex(entity, item.mountedLocation());
            if ((loc < 0) || (loc >= entity.locations())) {
                continue;
            }
            String mappedName = equipmentResolver.resolveEquipmentName(item, dominantLrmAmmo, dominantSrmAmmo);
            Mounted<?> match = findMatchingEquipment(entity, loc, mappedName, item);
            if (match != null) {
                destroyMounted(entity, match);
                notes.add(Messages.getString("DamageApplier.componentDestroyed",
                      match.getName(), entity.getLocationAbbr(loc)));
            }
        }

        return String.join(", ", notes);
    }

    /**
     * Scales an original MegaMek armor or internal structure value proportionally to an HBS current/max ratio.
     *
     * @param originalMax       original tabletop points on the MegaMek entity
     * @param hbsCurrent        current HBS value
     * @param hbsMax            maximum/assigned HBS value
     * @param preserveMinimumOne when {@code true}, positive {@code hbsCurrent} clamps to at least {@code 1}
     *
     * @return scaled tabletop value in {@code [0, originalMax]}
     */
    public static int scaleProportional(
          int originalMax, double hbsCurrent, double hbsMax, boolean preserveMinimumOne) {
        if ((originalMax <= 0) || (hbsMax <= 0.0) || (hbsCurrent <= 0.0)) {
            return 0;
        }
        double ratio = Math.clamp(hbsCurrent / hbsMax, 0.0, 1.0);
        int scaled = (int) Math.round(originalMax * ratio);
        if (preserveMinimumOne && (scaled == 0)) {
            scaled = 1;
        }
        return Math.clamp(scaled, 0, originalMax);
    }

    private static int resolveLocationIndex(Entity entity, @Nullable String hbsLocation) {
        if (hbsLocation == null) {
            return -1;
        }
        if (entity instanceof Mek) {
            return CustomMtfBuilder.mapHbsLocation(hbsLocation);
        }
        if (entity instanceof Tank) {
            return switch (hbsLocation.trim().toLowerCase(Locale.ROOT)) {
                case "front" -> Tank.LOC_FRONT;
                case "left" -> Tank.LOC_LEFT;
                case "right" -> Tank.LOC_RIGHT;
                case "rear" -> Tank.LOC_REAR;
                case "turret" -> Tank.LOC_TURRET;
                default -> -1;
            };
        }
        return -1;
    }

    private static void destroyLocationCriticals(Entity entity, int loc) {
        int slotCount = entity.getNumberOfCriticalSlots(loc);
        for (int s = 0; s < slotCount; s++) {
            CriticalSlot cs = entity.getCritical(loc, s);
            if (cs != null) {
                cs.setHit(true);
                cs.setDestroyed(true);
                if (cs.getMount() != null) {
                    cs.getMount().setHit(true);
                    cs.getMount().setDestroyed(true);
                }
            }
        }
        for (Mounted<?> mounted : entity.getEquipment()) {
            if (mounted.getLocation() == loc) {
                mounted.setHit(true);
                mounted.setDestroyed(true);
            }
        }
    }

    /**
     * Finds the intact mount that stands for {@code item}: the exact equipment if the location has it, otherwise one
     * with a similar name. Ammunition never stands in for a weapon, or the other way round.
     */
    private static @Nullable Mounted<?> findMatchingEquipment(
          Entity entity, int loc, @Nullable String mappedName, UnitInfo.InventoryItem item) {
        List<Mounted<?>> candidates = new ArrayList<>();
        for (Mounted<?> mounted : entity.getEquipment()) {
            if ((mounted.getLocation() == loc) && !mounted.isDestroyed()) {
                candidates.add(mounted);
            }
        }

        EquipmentType mappedType = (mappedName == null) ? null : EquipmentType.get(mappedName);
        for (Mounted<?> mounted : candidates) {
            if (mounted.getType() == mappedType) {
                return mounted;
            }
        }

        boolean isAmmo = "AmmunitionBox".equalsIgnoreCase(item.componentDefType());
        String hbsName = TextHelper.normalize(item.uiName());
        for (Mounted<?> mounted : candidates) {
            String name = TextHelper.normalize(mounted.getName());
            if ((isAmmo == (mounted.getType() instanceof AmmoType)) && !hbsName.isEmpty() && !name.isEmpty()
                  && (name.contains(hbsName) || hbsName.contains(name))) {
                return mounted;
            }
        }
        return null;
    }

    private static void destroyMounted(Entity entity, Mounted<?> mounted) {
        mounted.setHit(true);
        mounted.setDestroyed(true);
        int loc = mounted.getLocation();
        if ((loc >= 0) && (loc < entity.locations())) {
            int slotCount = entity.getNumberOfCriticalSlots(loc);
            for (int s = 0; s < slotCount; s++) {
                CriticalSlot cs = entity.getCritical(loc, s);
                if ((cs != null) && (cs.getMount() == mounted)) {
                    cs.setHit(true);
                    cs.setDestroyed(true);
                }
            }
        }
    }
}
