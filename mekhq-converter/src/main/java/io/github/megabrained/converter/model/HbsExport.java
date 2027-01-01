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
 * Root data transfer object for an HBS BattleTech {@code hbs-export/v1} snapshot.
 *
 * @param schemaVersion   schema identifier (expected {@code "hbs-export/v1"})
 * @param exportedAtUtc   ISO-8601 UTC export timestamp
 * @param source          source game and exporter metadata
 * @param company         company name, dates, funds, and heraldry
 * @param location        current and visited planetary systems
 * @param ship            DropShip / Argo metadata and upgrades
 * @param reputation      faction reputation entries
 * @param personnel       pilots and commander entries
 * @param techs           supporting technical and medical personnel
 * @param units           Meks, vehicles, and other owned units
 * @param lastDropPairing last combat lance pairing of units to pilots
 * @param warnings        warnings emitted by the in-game exporter
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record HbsExport(
      String schemaVersion,
      @Nullable String exportedAtUtc,
      SourceInfo source,
      CompanyInfo company,
      LocationInfo location,
      ShipInfo ship,
      List<ReputationEntry> reputation,
      List<PilotInfo> personnel,
      TechRoster techs,
      List<UnitInfo> units,
      List<DropPairing> lastDropPairing,
      @Nullable List<String> warnings) {

    /**
     * Compact constructor normalizing optional collection fields to immutable empty lists.
     */
    public HbsExport {
        reputation = (reputation == null) ? List.of() : List.copyOf(reputation);
        personnel = (personnel == null) ? List.of() : List.copyOf(personnel);
        units = (units == null) ? List.of() : List.copyOf(units);
        lastDropPairing = (lastDropPairing == null) ? List.of() : List.copyOf(lastDropPairing);
        warnings = (warnings == null) ? List.of() : List.copyOf(warnings);
    }
}
