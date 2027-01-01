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
 * Current and visited star system information from an HBS BattleTech export.
 *
 * @param currentSystemId    HBS star system def ID
 * @param currentSystemName  current star system display name
 * @param targetSystemId     navigation target def ID, or {@code null}
 * @param targetSystemName   navigation target display name, or {@code null}
 * @param visitedSystemIds   visited system def IDs
 * @param visitedSystemNames visited system display names
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LocationInfo(
      @Nullable String currentSystemId,
      @Nullable String currentSystemName,
      @Nullable String targetSystemId,
      @Nullable String targetSystemName,
      @Nullable List<String> visitedSystemIds,
      @Nullable List<String> visitedSystemNames) {

    public LocationInfo {
        visitedSystemIds = (visitedSystemIds == null) ? List.of() : List.copyOf(visitedSystemIds);
        visitedSystemNames = (visitedSystemNames == null) ? List.of() : List.copyOf(visitedSystemNames);
    }
}
