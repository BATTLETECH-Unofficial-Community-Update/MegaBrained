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
 * Company-level campaign metadata from an HBS BattleTech export.
 *
 * @param name              mercenary company name
 * @param factionId         HBS company faction identifier, or {@code null}
 * @param campaignStartDate ISO-8601 campaign start date
 * @param daysPassed        days elapsed since start
 * @param currentDate       ISO-8601 current campaign date
 * @param funds             liquid C-Bills balance
 * @param morale            HBS company morale
 * @param mekTechSkill      aggregate bay technical skill points
 * @param medTechSkill      aggregate med-bay skill points
 * @param reputation        MRB / company reputation score
 * @param companyTags       HBS company tags
 * @param heraldry          company heraldry metadata, or {@code null}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CompanyInfo(
      String name,
      @Nullable String factionId,
      String campaignStartDate,
      int daysPassed,
      String currentDate,
      long funds,
      int morale,
      // CHECKSTYLE IGNORE ForbiddenWords FOR 1 LINES
      @JsonProperty("mechTechSkill") int mekTechSkill,
      int medTechSkill,
      int reputation,
      @Nullable List<String> companyTags,
      @Nullable HeraldryInfo heraldry) {

    public CompanyInfo {
        companyTags = (companyTags == null) ? List.of() : List.copyOf(companyTags);
    }

    /**
     * Company heraldry metadata from HBS BattleTech.
     *
     * @param id             heraldry definition ID
     * @param name           heraldry display name
     * @param textureLogoId  texture logo asset ID
     * @param primaryColor   hex color string
     * @param secondaryColor hex color string
     * @param tertiaryColor  hex color string
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HeraldryInfo(
          @Nullable String id,
          @Nullable String name,
          @Nullable String textureLogoId,
          @Nullable String primaryColor,
          @Nullable String secondaryColor,
          @Nullable String tertiaryColor) {
    }
}
