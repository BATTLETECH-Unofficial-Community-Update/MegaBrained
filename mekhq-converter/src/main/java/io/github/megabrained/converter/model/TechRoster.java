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
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.annotation.Nullable;

/**
 * Support technician and medical staff lists from an HBS BattleTech export.
 *
 * @param mekTechs bay technicians
 * @param medTechs medical officers / technicians
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TechRoster(
      // CHECKSTYLE IGNORE ForbiddenWords FOR 1 LINES
      @JsonProperty("mechTechs") @Nullable List<TechEntry> mekTechs,
      @Nullable List<TechEntry> medTechs) {

    public TechRoster {
        mekTechs = (mekTechs == null) ? List.of() : List.copyOf(mekTechs);
        medTechs = (medTechs == null) ? List.of() : List.copyOf(medTechs);
    }

    /**
     * Individual technician or medical officer entry.
     *
     * @param id      HBS definition identifier
     * @param name    display name
     * @param details biographical or role details, or {@code null}
     * @param skill   HBS tech/med skill contribution
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TechEntry(String id, String name, @Nullable String details, int skill) {
    }
}
