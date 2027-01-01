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
package io.github.megabrained.converter.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.annotation.Nullable;

/**
 * Combat unit entry (BattleMek, vehicle, or aerospace unit) from an HBS BattleTech export.
 *
 * @param guid             unique bay instance GUID
 * @param baySlot          bay slot index
 * @param readyState       {@code "active"} or {@code "readying"}
 * @param unitKind         kind string ({@code "vehicle"}, {@code "aerospace"}, or Mek kind)
 * @param defId            unit definition ID, or {@code null}
 * @param chassisId        chassis definition ID, or {@code null}
 * @param uiName           UI display name, or {@code null}
 * @param name             chassis display name, or {@code null}
 * @param tonnage          unit tonnage
 * @param topSpeed         top speed value
 * @param walkVelocity     walk velocity value
 * @param stockDiffStatus  {@code "stock"}, {@code "modified"}, or {@code "unknown"}
 * @param tags             unit tags
 * @param locations        per-location armor, internal structure, and damage status
 * @param inventory        mounted weapons, ammo, heat sinks, jump jets, and upgrades
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UnitInfo(
      String guid,
      int baySlot,
      String readyState,
      String unitKind,
      @Nullable String defId,
      @Nullable String chassisId,
      @Nullable String uiName,
      @Nullable String name,
      double tonnage,
      double topSpeed,
      double walkVelocity,
      @Nullable String stockDiffStatus,
      @Nullable List<String> tags,
      @Nullable List<LocationDamage> locations,
      @Nullable List<InventoryItem> inventory) {

    /**
     * Exact HBS JSON literal for BattleMek unit kind.
     */
    // CHECKSTYLE IGNORE ForbiddenWords FOR 1 LINES
    public static final String KIND_MEK = "mech";

    /**
     * Exact HBS JSON literal for combat vehicle unit kind.
     */
    public static final String KIND_VEHICLE = "vehicle";

    public UnitInfo {
        tags = (tags == null) ? List.of() : List.copyOf(tags);
        locations = (locations == null) ? List.of() : List.copyOf(locations);
        inventory = (inventory == null) ? List.of() : List.copyOf(inventory);
    }

    /**
     * Returns {@code true} if this unit is a BattleMek.
     *
     * @return {@code true} when {@code unitKind} matches HBS's BattleMek kind string
     */
    public boolean isMek() {
        return KIND_MEK.equalsIgnoreCase(unitKind);
    }

    /**
     * Returns {@code true} if this unit is a ground or combat vehicle.
     *
     * @return {@code true} when {@code unitKind} is {@code "vehicle"}
     */
    public boolean isVehicle() {
        return KIND_VEHICLE.equalsIgnoreCase(unitKind);
    }

    /**
     * Returns a human-readable display label for reporting.
     *
     * @return best available display name
     */
    public String displayLabel() {
        if ((uiName != null) && !uiName.isBlank()) {
            return uiName;
        }
        if ((name != null) && !name.isBlank()) {
            return name;
        }
        if ((defId != null) && !defId.isBlank()) {
            return defId;
        }
        return guid;
    }

    /**
     * Per-location armor and internal structure state (HBS 5x scale).
     *
     * @param location                 HBS location name (e.g. {@code "CenterTorso"}, {@code "Front"})
     * @param currentArmor             remaining front armor
     * @param assignedArmor            configured maximum front armor
     * @param currentRearArmor         remaining rear armor, or {@code null}/{@code -1}
     * @param assignedRearArmor        configured maximum rear armor, or {@code null}/{@code -1}
     * @param currentInternalStructure remaining internal structure
     * @param maxInternalStructure     maximum internal structure, or {@code null}
     * @param damageLevel              HBS damage level string (e.g. {@code "Functional"}, {@code "Destroyed"})
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LocationDamage(
          String location,
          double currentArmor,
          double assignedArmor,
          @Nullable Double currentRearArmor,
          @Nullable Double assignedRearArmor,
          double currentInternalStructure,
          @Nullable Double maxInternalStructure,
          String damageLevel) {
    }

    /**
     * Mounted weapon, ammunition bin, heat sink, jump jet, or upgrade component.
     *
     * @param componentDefId   HBS component definition ID
     * @param componentDefType HBS component type ({@code "Weapon"}, {@code "AmmunitionBox"}, {@code "HeatSink"}, etc.)
     * @param uiName           display name, or {@code null}
     * @param mountedLocation  HBS mounted location name
     * @param damageLevel      HBS component damage level
     * @param weaponSubType    HBS weapon subtype, or {@code null}
     * @param ammoCategoryId   ammo category identifier, or {@code null}
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record InventoryItem(
          String componentDefId,
          String componentDefType,
          @Nullable String uiName,
          String mountedLocation,
          String damageLevel,
          @Nullable String weaponSubType,
          @Nullable String ammoCategoryId) {
    }
}
